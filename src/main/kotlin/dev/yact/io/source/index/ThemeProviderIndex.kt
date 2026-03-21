package dev.yact.io.source.index

import com.intellij.util.indexing.*
import com.intellij.util.io.EnumeratorStringDescriptor
import com.intellij.util.io.KeyDescriptor
import org.jetbrains.kotlin.idea.KotlinFileType
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtTreeVisitorVoid

/**
 * A file-based scalar index that tracks where theme properties are provided or assigned
 * across the project's Kotlin source files.
 *
 * This index captures two patterns commonly found in Jetpack Compose theming:
 * - **Named arguments in constructor-like calls** (e.g., `Palette(buttonHeight = 48.dp)`) — the argument
 *   name `buttonHeight` is indexed as a key.
 * - **`provides` infix expressions** (e.g., `LocalColors provides LightPalette`) — the left-hand side
 *   identifier `LocalColors` is indexed as a key.
 *
 * Being a [ScalarIndexExtension], it stores only keys (property names) with no associated values,
 * which is sufficient for existence checks and file-level lookups. The actual PSI resolution
 * is deferred to [ThemeProviderIndexQuery].
 *
 * @see ThemeProviderIndexQuery for querying matched PSI elements from this index
 * @see ThemeColorIndex for a complementary index that also extracts color integer values
 */
public class ThemeProviderIndex : ScalarIndexExtension<String>() {

    override fun getName(): ID<String, Void> = NAME

    /**
     * Builds the index map for a single Kotlin file by visiting its PSI tree.
     *
     * The indexer walks the entire PSI tree looking for two node types:
     * - [KtCallExpression]: extracts named argument names from constructor-like calls
     *   (callee starts with an uppercase letter) while filtering out common Compose
     *   framework arguments via [IGNORED_ARG_NAMES].
     * - [KtBinaryExpression]: extracts the left-hand identifier from `provides` expressions,
     *   stripping any package/qualifier prefix.
     *
     * @return a map of property name keys to `null` values (scalar index stores keys only)
     */
    override fun getIndexer(): DataIndexer<String, Void, FileContent> = DataIndexer { inputData ->
        val map = mutableMapOf<String, Void?>()
        val psiFile = inputData.psiFile as? KtFile ?: return@DataIndexer map

        psiFile.accept(object : KtTreeVisitorVoid() {
            override fun visitCallExpression(expression: KtCallExpression) {
                super.visitCallExpression(expression)

                // Only consider constructor-like calls (uppercase first letter) to filter out
                // regular function calls like remember(), mutableStateOf(), etc.
                val calleeName = expression.calleeExpression?.text ?: return
                if (calleeName.firstOrNull()?.isUpperCase() != true) return

                // Extract each named argument as a potential theme property assignment
                expression.valueArguments.forEach { arg ->
                    val argName = arg.getArgumentName()?.asName?.asString() ?: return@forEach
                    // Skip common Compose framework arguments that are unlikely to be theme properties
                    if (argName !in IGNORED_ARG_NAMES) {
                        map[argName] = null
                    }
                }
            }

            override fun visitBinaryExpression(expression: KtBinaryExpression) {
                super.visitBinaryExpression(expression)

                // Match CompositionLocal `provides` expressions (e.g., LocalColors provides LightPalette).
                // The left-hand side is the CompositionLocal name, potentially qualified with a package prefix.
                if (expression.operationReference.text == "provides") {
                    val name = expression.left?.text?.substringAfterLast('.') ?: return
                    map[name] = null
                }
            }
        })
        map
    }

    /** Uses string-based key serialization for the index storage. */
    override fun getKeyDescriptor(): KeyDescriptor<String> = EnumeratorStringDescriptor.INSTANCE

    /**
     * Index version — must be incremented whenever the indexing logic changes
     * to trigger a full re-index of all project files.
     */
    override fun getVersion(): Int = 12

    /** Restricts indexing to Kotlin files only. */
    override fun getInputFilter(): FileBasedIndex.InputFilter = DefaultFileTypeSpecificInputFilter(KotlinFileType.INSTANCE)

    /** The index depends on file content, so it is rebuilt when a Kotlin file changes. */
    override fun dependsOnFileContent(): Boolean = true

    public companion object {
        /** Unique identifier used to reference this index from queries and other extensions. */
        public val NAME: ID<String, Void> = ID.create("dev.yact.io.ThemeProviderIndex")

        /**
         * Common Compose framework argument names that should be excluded from indexing.
         *
         * These arguments appear frequently in Composable calls (e.g., `modifier`, `onClick`,
         * `content`) but are never theme property assignments, so indexing them would produce
         * excessive noise and degrade lookup performance.
         */
        private val IGNORED_ARG_NAMES = setOf(
            "text", "modifier", "onClick", "onValueChange", "onDismissRequest",
            "content", "enabled", "visible", "color", "style", "shape",
            "contentDescription", "imageVector", "painter", "contentAlignment",
            "horizontalArrangement", "verticalArrangement", "contentPadding"
        )
    }
}
