package dev.yact.io.source.provider

import com.intellij.codeInsight.codeVision.*
import com.intellij.codeInsight.codeVision.ui.model.ClickableTextCodeVisionEntry
import com.intellij.codeInsight.daemon.impl.PsiElementListNavigator
import com.intellij.codeInsight.hints.codeVision.DaemonBoundCodeVisionProvider
import com.intellij.ide.util.DefaultPsiElementCellRenderer
import com.intellij.openapi.application.runReadAction
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.TextRange
import com.intellij.psi.*
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.util.indexing.FileBasedIndex
import dev.yact.io.source.index.ThemeProviderIndex
import dev.yact.io.source.index.ThemeProviderIndexQuery
import org.jetbrains.kotlin.psi.*

/**
 * Code Vision (inline lens) provider that displays assignment counts for theme class properties.
 *
 * For each property or constructor parameter inside a Kotlin class (typically a theme data class
 * like `Palette` or `Typography`), this provider shows an inline hint like `"2 assignments"`
 * above the property. Clicking the hint opens a popup listing all assignment sites, enabling
 * direct navigation to where each theme value is configured.
 *
 * This complements [CompositionLocalCodeVisionProvider] which targets CompositionLocal declarations.
 * Together, they cover both levels of the Compose theming hierarchy:
 * - CompositionLocal declarations → how many providers exist
 * - Theme class properties → how many assignment sites exist
 *
 * @see CompositionLocalCodeVisionProvider for the CompositionLocal-focused lens
 * @see ThemeProviderIndex for the underlying file-based index
 */
public class ThemeAssignmentCodeVisionProvider : DaemonBoundCodeVisionProvider {
    private companion object {
        private val LOG = logger<ThemeAssignmentCodeVisionProvider>()
    }

    /** Unique identifier for this code vision provider, used by the platform for settings persistence. */
    override val id: String = "ThemeAssignmentCodeVisionProvider"

    /** Human-readable name shown in Settings > Editor > Code Vision. */
    override val name: String = "Theme Assignment Hints"

    /** No ordering constraints relative to other code vision providers. */
    override val relativeOrderings: List<CodeVisionRelativeOrdering> = emptyList()

    /** Positions the lens above the declaration line. */
    override val defaultAnchor: CodeVisionAnchorKind = CodeVisionAnchorKind.Top

    /**
     * Computes code vision entries for all properties within Kotlin classes in the given file.
     *
     * Iterates over class declarations, collecting both primary constructor parameters and
     * class-body properties. For each named member, queries [ThemeProviderIndex] for the number
     * of files that assign a value to that property name. Members with at least one assignment
     * get a clickable lens entry.
     *
     * @param editor the current editor instance
     * @param file the PSI file being analyzed
     * @return a list of text range / code vision entry pairs for the platform to render
     */
    override fun computeForEditor(editor: Editor, file: PsiFile): List<Pair<TextRange, CodeVisionEntry>> {
        val lenses = mutableListOf<Pair<TextRange, CodeVisionEntry>>()
        if (file !is KtFile) return lenses

        val project = file.project

        if (DumbService.isDumb(project)) return lenses

        // Scan all top-level class declarations in the file
        file.declarations.filterIsInstance<KtClass>().forEach { ktClass ->
            // Combine constructor parameters and class-body properties into a single list
            val members = ktClass.primaryConstructorParameters + ktClass.getProperties()

            for (member in members) {
                val namedMember = member as? KtNamedDeclaration ?: continue
                val identifier = namedMember.nameIdentifier ?: continue

                val propertyName = identifier.text

                // Count how many files contain an assignment for this property name
                val count = countAssignments(propertyName, project)
                if (count == 0) continue

                val range = identifier.textRange

                val entry = ClickableTextCodeVisionEntry(
                    providerId = id,
                    text = "$count assignments",
                    onClick = { _, currentEditor ->
                        if (currentEditor != null) {
                            openAssignmentsPopup(propertyName, project, currentEditor)
                        }
                    }
                )
                lenses.add(range to entry)
            }
        }
        return lenses
    }

    /**
     * Returns the number of files that contain an assignment for the given [propertyName].
     *
     * Uses the file-based index for a fast count without PSI traversal.
     *
     * @param propertyName the theme property name to count assignments for
     * @param project the current project
     * @return the number of files containing an assignment for this property
     */
    private fun countAssignments(propertyName: String, project: Project): Int {
        val scope = GlobalSearchScope.projectScope(project)
        return FileBasedIndex.getInstance()
            .getContainingFiles(ThemeProviderIndex.NAME, propertyName, scope)
            .size
    }

    /**
     * Opens a navigation popup listing all assignment sites for the given [propertyName].
     *
     * The search runs on a background thread to avoid blocking the UI. Results are collected
     * as [SmartPsiElementPointer]s to survive PSI invalidation between the background search
     * and the EDT popup display.
     *
     * @param propertyName the theme property name to search assignments for
     * @param project the current project
     * @param editor the editor where the popup should appear
     */
    private fun openAssignmentsPopup(propertyName: String, project: Project, editor: Editor) {
        object : Task.Backgroundable(project, "Searching assignments for $propertyName...", true) {
            private val targetPointers = mutableListOf<SmartPsiElementPointer<PsiElement>>()

            override fun run(indicator: ProgressIndicator) {
                runReadAction {
                    if (DumbService.isDumb(project)) return@runReadAction

                    // Use smart pointers to keep references valid across thread boundaries
                    val pointerManager = SmartPointerManager.getInstance(project)
                    ThemeProviderIndexQuery.findMatches(
                        project, propertyName, indicator = indicator
                    ).forEach { match ->
                        targetPointers.add(pointerManager.createSmartPsiElementPointer(match.element))
                    }
                }
            }

            override fun onSuccess() {
                if (editor.isDisposed) return
                val targets = targetPointers.mapNotNull { it.element as? NavigatablePsiElement }
                if (targets.isNotEmpty()) {
                    PsiElementListNavigator.openTargets(
                        editor,
                        targets.toTypedArray(),
                        "Assignments for $propertyName",
                        "Assignments",
                        DefaultPsiElementCellRenderer()
                    )
                }
            }

            override fun onThrowable(error: Throwable) {
                LOG.error("Failed to search assignments for $propertyName", error)
            }
        }.queue()
    }
}
