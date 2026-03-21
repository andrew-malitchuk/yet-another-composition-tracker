# provider

Editor enhancement providers that render UI elements (gutter icons, inline lenses, color swatches)
by querying the file-based indexes.

## Overview

This package contains all IntelliJ extension point implementations that enhance the editor
experience for Compose theme code. Each provider is registered in `plugin.xml` and is
invoked automatically by the IntelliJ platform during editor rendering or daemon analysis passes.

All providers follow a common performance pattern:
1. **Fast index check** — verify data existence via the file-based index (cheap).
2. **Lazy/deferred resolution** — resolve actual PSI targets only when needed (on click or in background).

## Files

### `CompositionLocalLineMarkerProvider.kt`
Gutter icon on CompositionLocal **definitions** (`compositionLocalOf { ... }` or
`staticCompositionLocalOf { ... }`). Clicking the icon navigates to all `provides` sites.
Targets are resolved lazily on click.

### `CompositionLocalReferenceLineMarkerProvider.kt`
Gutter icon on CompositionLocal **references/usages** (any identifier starting with `"Local"`).
Clicking navigates to the `provides` sites. Useful for understanding where a consumed
CompositionLocal value originates.

### `CompositionLocalCodeVisionProvider.kt`
Code Vision lens for CompositionLocal declarations. Displays `"N providers"` above properties
whose names start with `"Local"`. Clicking opens a popup listing all provider sites.
Ordered before the built-in "references" lens.

### `ThemeAssignmentCodeVisionProvider.kt`
Code Vision lens for theme class properties. Displays `"N assignments"` above constructor
parameters and class properties. Clicking opens a popup listing all assignment sites.
Targets both `provides` expressions and named argument assignments.

### `ThemeColorProvider.kt`
Color swatch provider that renders colored rectangles in the gutter next to theme color
references. Queries `ThemeColorIndex` for ARGB values and caches results per PSI element.
Color editing (clicking the swatch to change the value) is not supported.

## Registration

All providers are registered as IntelliJ extension points in:
```
src/main/resources/META-INF/plugin.xml
```

Extension types used:
- `codeInsight.lineMarkerProvider` — for gutter icon providers
- `codeInsight.daemonBoundCodeVisionProvider` — for Code Vision lens providers
- `colorProvider` — for the color swatch provider
