package dev.yact.io.source.action

import com.intellij.codeInsight.navigation.PsiTargetNavigator
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.actionSystem.*
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.progress.*
import com.intellij.openapi.project.DumbService
import com.intellij.psi.*
import com.intellij.psi.util.PsiTreeUtil
import dev.yact.io.source.index.ThemeProviderIndexQuery
import org.jetbrains.kotlin.psi.*

/**
 * Editor action that navigates from a theme property reference to its assignment sites.
 *
 * Bound to the `Ctrl+Shift+G` keyboard shortcut, this action reads the identifier under
 * the caret, queries [ThemeProviderIndexQuery] for all locations where that property is
 * assigned (via named arguments or `provides` expressions), and opens a navigation popup
 * if multiple targets are found — or jumps directly if there is exactly one.
 *
 * When no assignments are found, a balloon notification is shown to inform the user
 * rather than silently doing nothing.
 *
 * The search runs on a background thread with progress indication to keep the UI responsive,
 * and uses [SmartPsiElementPointer]s to safely pass PSI references from the background
 * thread back to the EDT for navigation.
 *
 * The action is only enabled in Kotlin files when the project is not in dumb mode
 * (i.e., indexing has completed).
 *
 * @see ThemeProviderIndexQuery for the underlying search logic
 */
public class ThemeNavigationAction : AnAction() {
    private companion object {
        private val LOG = logger<ThemeNavigationAction>()

        /** Notification group ID — must match the ID registered in plugin.xml. */
        private const val NOTIFICATION_GROUP_ID = "YACT Notifications"
    }

    /** Specifies that action visibility/enablement is computed on a background thread. */
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    /**
     * Controls action visibility and enablement based on the current editor context.
     *
     * The action is visible and enabled only when:
     * - A project is open
     * - The project is not in dumb mode (indexes are available)
     * - The currently open file is a Kotlin file
     *
     * @param e the action event providing access to the editor context
     */
    override fun update(e: AnActionEvent) {
        val project = e.project
        val file = e.getData(CommonDataKeys.PSI_FILE)
        e.presentation.isEnabledAndVisible =
            project != null && !DumbService.isDumb(project) && file is KtFile
    }

    /**
     * Performs the navigation action when triggered by the user.
     *
     * Resolves the identifier under the caret to a property name, then launches a background
     * task to search for all assignment sites via [ThemeProviderIndexQuery]. On completion,
     * either navigates to found targets or shows a "no results" notification.
     *
     * @param e the action event providing access to the editor, file, and project
     */
    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        if (DumbService.isDumb(project)) return
        val editor = e.getData(CommonDataKeys.EDITOR) ?: return
        val file = e.getData(CommonDataKeys.PSI_FILE) as? KtFile ?: return

        // Find the PSI element at the caret position
        val element = file.findElementAt(editor.caretModel.offset) ?: return

        // Walk up the PSI tree to find the enclosing name reference expression
        val propertyName = PsiTreeUtil.getNonStrictParentOfType(
            element, KtNameReferenceExpression::class.java
        )?.getReferencedName() ?: return

        object : Task.Backgroundable(project, "Searching for '$propertyName' assignments...") {
            // Smart pointers survive PSI invalidation between the background thread and EDT callback
            private val targetPointers = mutableListOf<SmartPsiElementPointer<PsiElement>>()

            override fun run(indicator: ProgressIndicator) {
                ReadAction.run<Exception> {
                    val pointerManager = SmartPointerManager.getInstance(project)
                    ThemeProviderIndexQuery.findMatches(
                        project, propertyName, indicator = indicator
                    ).forEach { match ->
                        targetPointers.add(pointerManager.createSmartPsiElementPointer(match.element))
                    }
                }
            }

            override fun onSuccess() {
                // Ensure the editor is still valid before attempting navigation
                if (editor.isDisposed) return
                val targets = targetPointers.mapNotNull { it.element as? NavigatablePsiElement }

                if (targets.isEmpty()) {
                    // Notify the user that no assignments were found instead of silently doing nothing
                    NotificationGroupManager.getInstance()
                        .getNotificationGroup(NOTIFICATION_GROUP_ID)
                        .createNotification(
                            "No assignments found for '$propertyName'",
                            NotificationType.INFORMATION
                        )
                        .notify(project)
                    return
                }

                // PsiTargetNavigator handles single-target direct jump and multi-target popup
                PsiTargetNavigator(targets)
                    .navigate(editor, "Assignments for '$propertyName'")
            }

            override fun onThrowable(error: Throwable) {
                LOG.error("Failed to search assignments for '$propertyName'", error)
            }
        }.queue()
    }
}
