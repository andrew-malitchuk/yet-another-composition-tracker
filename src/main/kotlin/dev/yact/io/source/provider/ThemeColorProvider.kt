package dev.yact.io.source.provider

import com.intellij.openapi.editor.ElementColorProvider
import com.intellij.openapi.project.DumbService
import com.intellij.psi.PsiElement
import com.intellij.psi.impl.source.tree.LeafPsiElement
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import com.intellij.util.indexing.FileBasedIndex
import com.intellij.psi.util.PsiModificationTracker
import dev.yact.io.source.index.ThemeColorIndex
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import java.awt.Color

/**
 * Editor color provider that renders inline color swatches in the gutter for theme color references.
 *
 * When a Kotlin identifier references a theme property that has an associated color value
 * in the [ThemeColorIndex], this provider returns the corresponding [Color] so the IDE
 * displays a small colored rectangle in the gutter. This gives developers instant visual
 * feedback about which color a theme property resolves to, without needing to navigate
 * to the definition.
 *
 * Color values are cached per PSI element and invalidated automatically when the PSI tree
 * changes (e.g., after editing a file), ensuring the displayed swatches stay in sync
 * with the source code.
 *
 * If multiple color values exist for the same property name (e.g., light and dark theme variants),
 * the first indexed value is used (typically the light theme).
 *
 * @see ThemeColorIndex for the underlying index that maps property names to ARGB integers
 */
public class ThemeColorProvider : ElementColorProvider {

    /**
     * Resolves a color for the given PSI element, if it references a known theme color property.
     *
     * Only leaf PSI elements (tokens) whose parent is a [KtNameReferenceExpression] are considered.
     * This ensures we only match actual identifier usages, not string literals or comments.
     *
     * @param element the PSI element to inspect
     * @return a [Color] if the element references a known theme color, or `null` otherwise
     */
    override fun getColorFrom(element: PsiElement): Color? {
        // Only process leaf tokens (individual identifiers), not composite PSI nodes
        if (element !is LeafPsiElement) return null
        val parent = element.parent as? KtNameReferenceExpression ?: return null

        val propertyName = parent.getReferencedName()
        // Skip very short names to avoid unnecessary index lookups for common tokens
        if (propertyName.length < 3) return null

        val project = element.project
        // Indexes are unavailable during dumb mode
        if (DumbService.isDumb(project)) return null

        // Query the color index with caching — the cached value is automatically invalidated
        // when any PSI modification occurs, triggering a fresh index lookup on next access
        val colorInts = CachedValuesManager.getCachedValue(parent) {
            val values = FileBasedIndex.getInstance().getValues(
                ThemeColorIndex.NAME,
                parent.getReferencedName(),
                GlobalSearchScope.projectScope(parent.project)
            )
            CachedValueProvider.Result.create(values, PsiModificationTracker.MODIFICATION_COUNT)
        }

        val colorValue = colorInts.firstOrNull() ?: return null

        // Convert the packed ARGB integer to a java.awt.Color.
        // If the alpha channel is zero (common when authors omit alpha), default to fully opaque.
        return Color(
            (colorValue shr 16) and 0xFF,  // Red channel
            (colorValue shr 8) and 0xFF,   // Green channel
            colorValue and 0xFF,            // Blue channel
            if ((colorValue shr 24) and 0xFF == 0) 255 else (colorValue shr 24) and 0xFF  // Alpha channel
        )
    }

    /**
     * No-op: color editing is not supported for theme color references.
     *
     * Theme colors are defined in data class constructors or `provides` expressions,
     * so in-place color editing via the gutter swatch is not applicable.
     */
    override fun setColorTo(element: PsiElement, color: Color) {}
}
