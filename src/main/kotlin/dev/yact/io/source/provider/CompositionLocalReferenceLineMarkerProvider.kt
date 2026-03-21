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
import org.jetbrains.kotlin.psi.KtNameReferenceExpression

/**
 * Gutter line marker provider for CompositionLocal **reference/usage** sites.
 *
 * Unlike [CompositionLocalLineMarkerProvider] which targets definition sites, this provider
 * places gutter icons on every reference to a CompositionLocal (identified by the `Local` prefix
 * naming convention). Clicking the icon navigates to all `provides` sites for that CompositionLocal.
 *
 * This is particularly useful when reading Composable functions that consume theme values via
 * `LocalSomething.current` — the gutter icon gives instant access to where the value originates.
 *
 * Performance strategy:
 * 1. **Prefix filter** — only references starting with `"Local"` are considered, avoiding
 *    unnecessary index lookups for unrelated identifiers.
 * 2. **Fast index check** — verifies provider existence via [ThemeProviderIndex] before creating UI.
 * 3. **Lazy resolution** — actual navigation targets are computed only on user click.
 *
 * @see CompositionLocalLineMarkerProvider for markers on CompositionLocal *definition* sites
 */
public class CompositionLocalReferenceLineMarkerProvider : RelatedItemLineMarkerProvider() {

    /**
     * Inspects each PSI element and adds a gutter marker if it is a reference to a CompositionLocal
     * that has known providers in the project.
     *
     * @param element the PSI element being visited during the editor pass
     * @param result the collection to add any created line markers to
     */
    override fun collectNavigationMarkers(
        element: PsiElement,
        result: MutableCollection<in RelatedItemLineMarkerInfo<*>>
    ) {
        // Only mark name reference expressions (identifiers used in code)
        if (element !is KtNameReferenceExpression) return

        val propertyName = element.getReferencedName()
        // Convention: CompositionLocal names always start with "Local"
        if (!propertyName.startsWith("Local")) return

        val project = element.project

        // Indexes are unavailable during dumb mode
        if (DumbService.isDumb(project)) return

        val scope = GlobalSearchScope.projectScope(project)

        // Fast existence check via the file-based index
        val hasProviders = FileBasedIndex.getInstance()
            .getValues(ThemeProviderIndex.NAME, propertyName, scope)
            .isNotEmpty()

        if (hasProviders) {
            // Create a marker with lazy targets — the PSI walk only happens when the user clicks
            val builder = NavigationGutterIconBuilder.create(AllIcons.Gutter.ImplementedMethod)
                .setTooltipText("Navigate to providers for $propertyName")
                .setTargets(NotNullLazyValue.createValue {
                    if (DumbService.isDumb(project)) emptyList()
                    else ThemeProviderIndexQuery.findMatches(
                        project, propertyName, scope, setOf(MatchKind.PROVIDES)
                    ).map { it.element }
                })

            result.add(builder.createLineMarkerInfo(element))
        }
    }
}
