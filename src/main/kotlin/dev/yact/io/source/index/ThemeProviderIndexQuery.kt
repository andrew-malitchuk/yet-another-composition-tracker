package dev.yact.io.source.index

import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiManager
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.util.indexing.FileBasedIndex
import org.jetbrains.kotlin.psi.*

/**
 * Query helper for [ThemeProviderIndex] that resolves indexed property names
 * back to their concrete PSI elements.
 *
 * While [ThemeProviderIndex] only stores which files contain a given property name,
 * this object performs the second-pass PSI traversal to locate the exact expressions
 * where the property is assigned. This two-phase approach (index for fast file lookup,
 * then targeted PSI walk) keeps the index lightweight while still enabling precise navigation.
 */
public object ThemeProviderIndexQuery {

    /**
     * Describes the kind of match found during a PSI traversal.
     *
     * - [PROVIDES] — a `provides` infix expression (e.g., `LocalColors provides LightPalette`),
     *   where the matched element is the right-hand side (the provided value).
     * - [NAMED_ARG] — a named argument in a constructor-like call (e.g., `Palette(buttonHeight = 48.dp)`),
     *   where the matched element is the argument expression.
     */
    public enum class MatchKind { PROVIDES, NAMED_ARG }

    /**
     * A single match result pairing the resolved PSI element with its [MatchKind].
     *
     * @property element the PSI element representing the assigned/provided value
     * @property kind whether this match came from a `provides` expression or a named argument
     */
    public data class MatchResult(val element: PsiElement, val kind: MatchKind)

    /**
     * Finds all PSI elements that assign or provide a value for the given [propertyName].
     *
     * The method first queries [ThemeProviderIndex] for files known to contain [propertyName],
     * then walks each file's PSI tree to locate the exact expressions. This ensures results
     * are always consistent with the current file content (not stale index data).
     *
     * @param project the current IntelliJ project
     * @param propertyName the theme property or CompositionLocal name to search for
     * @param scope the search scope (defaults to the entire project)
     * @param kinds which match types to include; defaults to all types
     * @param indicator optional progress indicator for cancellation support in background tasks
     * @return a list of [MatchResult] entries, one per assignment/provider site found
     */
    public fun findMatches(
        project: Project,
        propertyName: String,
        scope: GlobalSearchScope = GlobalSearchScope.projectScope(project),
        kinds: Set<MatchKind> = MatchKind.entries.toSet(),
        indicator: ProgressIndicator? = null,
    ): List<MatchResult> {
        val results = mutableListOf<MatchResult>()

        // Phase 1: Use the file-based index for a fast lookup of candidate files
        val files = FileBasedIndex.getInstance()
            .getContainingFiles(ThemeProviderIndex.NAME, propertyName, scope)

        // Phase 2: Walk each candidate file's PSI tree to extract exact match locations
        files.forEach { vFile ->
            // Support cancellation for long-running searches
            indicator?.checkCanceled()
            val psiFile = PsiManager.getInstance(project).findFile(vFile) as? KtFile ?: return@forEach
            psiFile.accept(object : KtTreeVisitorVoid() {
                override fun visitBinaryExpression(expression: KtBinaryExpression) {
                    super.visitBinaryExpression(expression)
                    // Match `provides` expressions where the left side ends with the property name.
                    // The right-hand side is the value being provided (e.g., LightPalette).
                    if (MatchKind.PROVIDES in kinds &&
                        expression.operationReference.text == "provides" &&
                        expression.left?.text?.endsWith(propertyName) == true
                    ) {
                        expression.right?.let { results.add(MatchResult(it, MatchKind.PROVIDES)) }
                    }
                }

                override fun visitCallExpression(expression: KtCallExpression) {
                    super.visitCallExpression(expression)
                    // Match named arguments whose name matches the target property.
                    // The argument expression is the assigned value.
                    if (MatchKind.NAMED_ARG in kinds) {
                        expression.valueArguments.forEach { arg ->
                            if (arg.getArgumentName()?.asName?.asString() == propertyName) {
                                arg.getArgumentExpression()?.let {
                                    results.add(MatchResult(it, MatchKind.NAMED_ARG))
                                }
                            }
                        }
                    }
                }
            })
        }

        return results
    }
}
