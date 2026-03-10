# index

File-based indexes that provide fast, project-wide lookups for Compose theme properties
and CompositionLocal assignments.

## Overview

This package contains the data layer of the YACT plugin. Indexes run during IntelliJ's
background indexing phase, scanning every Kotlin file to extract and store theme-related
information. Other plugin components (providers, actions) query these indexes instead of
performing full PSI searches, which keeps editor operations fast and responsive.

## Files

### `ThemeProviderIndex.kt`
A scalar (keys-only) index that tracks where theme properties are assigned. It captures two patterns:
- **Named arguments** in constructor-like calls (e.g., `Palette(buttonHeight = 48.dp)`)
- **`provides` expressions** (e.g., `LocalColors provides LightPalette`)

Used for existence checks ("does this property have any assignments?") and file-level lookups.

### `ThemeProviderIndexQuery.kt`
A query helper that resolves `ThemeProviderIndex` entries back to concrete PSI elements.
While the index only stores which files contain a property name, this object performs a
targeted PSI walk on those files to locate the exact expressions. This two-phase approach
keeps the index lightweight while enabling precise navigation.

### `ThemeColorIndex.kt`
A key-value index that maps theme property names to their ARGB color integers. It extracts
color values from `Color(0x...)` constructor calls found in named arguments and `provides`
expressions. Used by `ThemeColorProvider` to render gutter color swatches without
re-parsing PSI at display time.

## Design Decisions

- **Scalar vs. key-value**: `ThemeProviderIndex` is scalar (no values) because we only need
  to know *which files* contain a property — the actual PSI resolution is deferred.
  `ThemeColorIndex` stores integer values because color data is needed at render time
  without PSI access.
- **Ignored argument names**: `ThemeProviderIndex` excludes common Compose framework arguments
  (e.g., `modifier`, `onClick`, `content`) to reduce noise in lookup results.
- **Version bumping**: Each index has a `getVersion()` that must be incremented when indexing
  logic changes, triggering a full re-index.
