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
import dev.yact.io.source.index.ThemeProviderIndexQuery.MatchKind
import org.jetbrains.kotlin.psi.*
import java.awt.event.MouseEvent

/**
 * Code Vision (inline lens) provider that displays provider counts for CompositionLocal declarations.
 *
 * For each top-level property whose name starts with `"Local"` (the Compose convention for
 * CompositionLocals), this provider renders an inline hint like `"3 providers"` above the
 * property declaration. Clicking the hint opens a popup listing all `provides` sites,
 * allowing direct navigation.
 *
 * This provider is daemon-bound, meaning it runs as part of the IntelliJ daemon analysis pass
 * and automatically refreshes when file content changes.
 *
 * The lens is ordered before the built-in "references" code vision to appear first in the
 * inline hint row.
 *
 * @see ThemeAssignmentCodeVisionProvider for a similar lens targeting theme class properties
 */
public class CompositionLocalCodeVisionProvider : DaemonBoundCodeVisionProvider {
    private companion object {
        private val LOG = logger<CompositionLocalCodeVisionProvider>()
    }

    /** Unique identifier for this code vision provider, used by the platform for settings persistence. */
    override val id: String = "CompositionLocalUsageProvider"

    /** Human-readable name shown in Settings > Editor > Code Vision. */
    override val name: String = "CompositionLocal Usage and Providers"

    /** Positions the lens above the declaration line. */
    override val defaultAnchor: CodeVisionAnchorKind = CodeVisionAnchorKind.Top

    /** Ensures this lens appears before the built-in "references" lens. */
    override val relativeOrderings: List<CodeVisionRelativeOrdering> = listOf(
        CodeVisionRelativeOrdering.CodeVisionRelativeOrderingBefore("references")
    )

    /**
     * Computes code vision entries for all CompositionLocal declarations in the given file.
     *
     * Iterates over top-level [KtProperty] declarations, filters for names starting with `"Local"`,
     * and queries [ThemeProviderIndex] for provider counts. Properties with at least one provider
     * get a clickable lens entry.
     *
     * @param editor the current editor instance
     * @param file the PSI file being analyzed
     * @return a list of text range / code vision entry pairs for the platform to render
     */
    override fun computeForEditor(editor: Editor, file: PsiFile): List<Pair<TextRange, CodeVisionEntry>> {
        if (file !is KtFile) return emptyList()
        val project = file.project
        if (DumbService.isDumb(project)) return emptyList()

        val lenses = mutableListOf<Pair<TextRange, CodeVisionEntry>>()

        file.declarations.filterIsInstance<KtProperty>().forEach { property ->
            val name = property.name ?: return@forEach
            // Only CompositionLocal properties (convention: names start with "Local")
            if (!name.startsWith("Local")) return@forEach

            val providerCount = getProviderCount(project, name)

            if (providerCount > 0) {
                val range = property.nameIdentifier?.textRange ?: property.textRange

                // Capture name in a local val for the click handler closure
                val propertyName = name
                val handler = { _: MouseEvent?, targetEditor: Editor ->
                    showProvidersPopup(targetEditor, propertyName, project)
                }

                lenses.add(range to ClickableTextCodeVisionEntry("$providerCount providers", id, handler))
            }
        }
        return lenses
    }

    /**
     * Returns the number of files that provide a value for the given [propertyName].
     *
     * Uses the file-based index for a fast count without PSI traversal.
     *
     * @param project the current project
     * @param propertyName the CompositionLocal name to count providers for
     * @return the number of files containing a provider for this property
     */
    private fun getProviderCount(project: Project, propertyName: String): Int {
        return FileBasedIndex.getInstance()
            .getValues(ThemeProviderIndex.NAME, propertyName, GlobalSearchScope.projectScope(project))
            .size
    }

    /**
     * Opens a navigation popup listing all `provides` sites for the given [propertyName].
     *
     * The search runs on a background thread to avoid blocking the UI. Results are collected
     * as [SmartPsiElementPointer]s to survive PSI invalidation between the background search
     * and the EDT popup display.
     *
     * @param editor the editor where the popup should appear
     * @param propertyName the CompositionLocal name to search providers for
     * @param project the current project
     */
    private fun showProvidersPopup(editor: Editor, propertyName: String, project: Project) {

        object : Task.Backgroundable(project, "Searching providers for $propertyName...", true) {
            private val targetPointers = mutableListOf<SmartPsiElementPointer<PsiElement>>()

            override fun run(indicator: ProgressIndicator) {
                runReadAction {
                    if (DumbService.isDumb(project)) return@runReadAction

                    // Use smart pointers to keep references valid across thread boundaries
                    val pointerManager = SmartPointerManager.getInstance(project)
                    ThemeProviderIndexQuery.findMatches(
                        project, propertyName, kinds = setOf(MatchKind.PROVIDES), indicator = indicator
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
                        "Providers for $propertyName",
                        "Providers",
                        DefaultPsiElementCellRenderer()
                    )
                }
            }

            override fun onThrowable(error: Throwable) {
                LOG.error("Failed to search providers for $propertyName", error)
            }
        }.queue()
    }
}
