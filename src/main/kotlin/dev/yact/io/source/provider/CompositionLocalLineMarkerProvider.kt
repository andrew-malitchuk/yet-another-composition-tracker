package dev.yact.io.source.provider

import com.intellij.codeInsight.daemon.RelatedItemLineMarkerInfo
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerProvider
import com.intellij.codeInsight.navigation.NavigationGutterIconBuilder
import com.intellij.icons.AllIcons
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.util.NotNullLazyValue
import com.intellij.psi.PsiElement
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.util.indexing.FileBasedIndex
import dev.yact.io.source.index.ThemeProviderIndex
import dev.yact.io.source.index.ThemeProviderIndexQuery
import dev.yact.io.source.index.ThemeProviderIndexQuery.MatchKind
import org.jetbrains.kotlin.psi.KtProperty

/**
 * Gutter line marker provider for CompositionLocal **definition** sites.
 *
 * When a top-level or class-level property is initialized with `compositionLocalOf { ... }` or
 * `staticCompositionLocalOf { ... }`, this provider places a gutter icon next to the property
 * declaration. Clicking the icon navigates to all locations where this CompositionLocal is
 * provided via the `provides` infix operator.
 *
 * The provider follows a two-step approach for performance:
 * 1. **Fast existence check** — queries [ThemeProviderIndex] to verify at least one provider exists
 *    before creating any UI elements.
 * 2. **Lazy target resolution** — the actual PSI targets are resolved only when the user clicks
 *    the gutter icon, avoiding expensive PSI traversals during editor rendering.
 *
 * @see CompositionLocalReferenceLineMarkerProvider for markers on CompositionLocal *usage* sites
 * @see ThemeProviderIndex for the underlying file-based index
 */
public class CompositionLocalLineMarkerProvider : RelatedItemLineMarkerProvider() {

    /**
     * Inspects each PSI element and adds a gutter marker if it is a CompositionLocal definition
     * that has at least one known provider in the project.
     *
     * @param element the PSI element being visited during the editor pass
     * @param result the collection to add any created line markers to
     */
    override fun collectNavigationMarkers(
        element: PsiElement,
        result: MutableCollection<in RelatedItemLineMarkerInfo<*>>
    ) {
        // Only interested in Kotlin property declarations
        if (element !is KtProperty) return

        val initializerText = element.initializer?.text ?: return

        // Check if the property is initialized with a CompositionLocal factory function
        if (initializerText.contains("compositionLocalOf") || initializerText.contains("staticCompositionLocalOf")) {
            val propertyName = element.name ?: return
            val project = element.project

            // Indexes are unavailable during dumb mode (e.g., while project is indexing)
            if (DumbService.isDumb(project)) return

            val scope = GlobalSearchScope.projectScope(project)

            // Quick index check: skip creating the marker if no providers exist
            val hasProviders = FileBasedIndex.getInstance()
                .getContainingFiles(ThemeProviderIndex.NAME, propertyName, scope)
                .isNotEmpty()

            if (!hasProviders) return

            // Build the gutter icon with lazy target resolution — targets are only computed on click
            val builder = NavigationGutterIconBuilder.create(AllIcons.Gutter.ImplementedMethod)
                .setTooltipText("Click to search for providers")
                .setTargets(NotNullLazyValue.createValue {
                    if (DumbService.isDumb(project)) emptyList()
                    else ThemeProviderIndexQuery.findMatches(
                        project, propertyName, scope, setOf(MatchKind.PROVIDES)
                    ).map { it.element }
                })

            // Anchor the marker to the property's name identifier for precise positioning
            val markerInfo = builder.createLineMarkerInfo(element.nameIdentifier ?: element)
            result.add(markerInfo)
        }
    }
}
