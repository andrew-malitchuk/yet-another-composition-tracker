# source

Root package for all plugin functionality related to Kotlin/Compose source code analysis.

This package is organized into three sub-packages, each responsible for a distinct layer
of the plugin's architecture:

## Sub-packages

### `index/`
File-based indexes that power fast, project-wide lookups. These indexes are the shared data
layer — they scan Kotlin files during IntelliJ's indexing phase and store structured data
(property names, color values) for efficient retrieval without repeated PSI traversals.

### `provider/`
Editor enhancement providers that consume index data to render UI elements:
- **Line marker providers** — gutter icons for navigating between CompositionLocal definitions
  and their `provides` sites.
- **Code Vision providers** — inline lenses showing assignment/provider counts above declarations.
- **Color provider** — gutter color swatches for theme color references.

### `action/`
User-triggered editor actions (keyboard shortcuts, menu items) that perform navigation
or other operations using the indexed data.

## Data Flow

```
Kotlin source files
        │
        ▼
   ┌─────────┐
   │  index/  │  ← Indexes scan files during IntelliJ indexing phase
   └────┬────┘
        │
        ├──────────────┐
        ▼              ▼
 ┌───────────┐   ┌──────────┐
 │ provider/ │   │ action/  │  ← Both query indexes for fast lookups
 └───────────┘   └──────────┘
```
