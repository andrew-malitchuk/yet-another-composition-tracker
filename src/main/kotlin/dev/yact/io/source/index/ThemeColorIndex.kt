package dev.yact.io.source.index

import com.intellij.psi.PsiElement
import com.intellij.util.indexing.*
import com.intellij.util.io.EnumeratorStringDescriptor
import com.intellij.util.io.KeyDescriptor
import com.intellij.util.io.DataExternalizer
import com.intellij.util.io.EnumeratorIntegerDescriptor
import org.jetbrains.kotlin.idea.KotlinFileType
import org.jetbrains.kotlin.psi.*

/**
 * A file-based index that maps theme property names to their associated color integer values.
 *
 * Unlike [ThemeProviderIndex] which only tracks property existence, this index also extracts
 * the actual color value from `Color(0x...)` constructor calls and stores it as an [Int].
 * This enables the editor to render inline color swatches without re-parsing PSI at display time.
 *
 * Two patterns are indexed:
 * - **Named arguments**: `Palette(primaryColor = Color(0xFF6200EE))` maps `"primaryColor"` to `0xFF6200EE`.
 * - **`provides` expressions**: `LocalPrimaryColor provides Color(0xFF6200EE)` maps `"LocalPrimaryColor"` to `0xFF6200EE`.
 *
 * @see ThemeProviderIndex for the complementary scalar index that tracks property existence only
 * @see dev.yact.io.source.provider.ThemeColorProvider for the gutter color swatch consumer
 */
public class ThemeColorIndex : FileBasedIndexExtension<String, Int>() {
    public companion object {
        /** Unique identifier used to reference this index from queries and other extensions. */
        public val NAME: ID<String, Int> = ID.create<String, Int>("dev.yact.io.ThemeColorIndex")

        /**
         * Regex for cleaning hex color literals before parsing.
         * Strips the `0x` prefix, underscores (digit separators), trailing `L` suffix,
         * and any whitespace that may appear in the source text.
         */
        private val HEX_CLEANUP_REGEX = Regex("0x|_|L$|\\s")
    }

    override fun getName(): ID<String, Int> = NAME

    /**
     * Builds the index map for a single Kotlin file by visiting its PSI tree.
     *
     * Walks the tree looking for:
     * - Constructor-like calls with named arguments whose values are `Color(0x...)` expressions.
     * - `provides` infix expressions whose right-hand side is a `Color(0x...)` call.
     *
     * @return a map of property name to packed ARGB color integer
     */
    override fun getIndexer(): DataIndexer<String, Int, FileContent> = DataIndexer { inputData ->
        val map = mutableMapOf<String, Int>()
        val psiFile = inputData.psiFile as? KtFile ?: return@DataIndexer map

        psiFile.accept(object : KtTreeVisitorVoid() {
            override fun visitCallExpression(expression: KtCallExpression) {
                super.visitCallExpression(expression)

                // Only consider constructor-like calls (uppercase first letter) to filter out
                // regular function calls that are unlikely to contain theme color assignments
                val calleeName = expression.calleeExpression?.text ?: return
                if (calleeName.firstOrNull()?.isUpperCase() != true) return

                // For each named argument, attempt to extract a Color integer from its value
                expression.valueArguments.forEach { arg ->
                    val argName = arg.getArgumentName()?.asName?.asString() ?: return@forEach
                    val argExpr = arg.getArgumentExpression() ?: return@forEach

                    extractColorInt(argExpr)?.let { color ->
                        map[argName] = color
                    }
                }
            }

            override fun visitBinaryExpression(expression: KtBinaryExpression) {
                super.visitBinaryExpression(expression)

                // Handle direct CompositionLocal color assignments:
                // e.g., LocalPrimaryColor provides Color(0xFF6200EE)
                if (expression.operationReference.text == "provides") {
                    val name = expression.left?.text?.substringAfterLast('.') ?: return
                    extractColorInt(expression.right ?: return)?.let { map[name] = it }
                }
            }
        })
        map
    }

    /**
     * Attempts to extract a packed ARGB color integer from a PSI element.
     *
     * Looks for a `Color(...)` call expression either as the element itself or as a direct
     * child. The first argument is expected to be a hex literal (e.g., `0xFF6200EE`).
     * Hex prefixes, underscores, and trailing `L` suffixes are stripped before parsing.
     *
     * @param element the PSI element to inspect (typically an argument expression)
     * @return the parsed ARGB color as an [Int], or `null` if the element is not a recognized color call
     */
    private fun extractColorInt(element: PsiElement): Int? {
        // The Color call may be the element itself or nested one level deep
        val call = if (element is KtCallExpression) element
        else element.children.filterIsInstance<KtCallExpression>().firstOrNull()

        if (call?.calleeExpression?.text == "Color") {
            val arg = call.valueArguments.firstOrNull()?.getArgumentExpression()?.text ?: return null
            return try {
                // Clean the hex string and parse as Long first to handle unsigned 32-bit values,
                // then narrow to Int for compact storage
                arg.replace(HEX_CLEANUP_REGEX, "").toLong(16).toInt()
            } catch (e: NumberFormatException) { null }
        }
        return null
    }

    /** Uses string-based key serialization for property names. */
    override fun getKeyDescriptor(): KeyDescriptor<String> = EnumeratorStringDescriptor.INSTANCE

    /** Uses integer serialization for the packed ARGB color values. */
    override fun getValueExternalizer(): DataExternalizer<Int> = EnumeratorIntegerDescriptor.INSTANCE

    /**
     * Index version — must be incremented whenever the indexing logic changes
     * to trigger a full re-index of all project files.
     */
    override fun getVersion(): Int = 8

    /** Restricts indexing to Kotlin files only. */
    override fun getInputFilter(): FileBasedIndex.InputFilter = DefaultFileTypeSpecificInputFilter(KotlinFileType.INSTANCE)

    /** The index depends on file content, so it is rebuilt when a Kotlin file changes. */
    override fun dependsOnFileContent(): Boolean = true
}
