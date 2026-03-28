![img_logo_big_filled.png](docs/img/img_logo_big_filled.png)

[![YACT Plugin](https://img.shields.io/badge/JetBrains-Marketplace-blue)](https://plugins.jetbrains.com/plugin/30820--yact-yet-another-composition-tracer)
[![Version](https://img.shields.io/jetbrains/plugin/v/30820--yact-yet-another-composition-tracer)](https://plugins.jetbrains.com/plugin/30820--yact-yet-another-composition-tracer)
[![Rating](https://img.shields.io/jetbrains/plugin/r/rating/30820--yact-yet-another-composition-tracer)](https://plugins.jetbrains.com/plugin/30820--yact-yet-another-composition-tracer)

# YACT

## Overview

__YACT__ - Yet Another Composition Tracer - navigate, visualize, and trace Jetpack Compose `CompositionLocal` providers with ease.

YACT is an IntelliJ/Android Studio plugin that brings first-class navigation, Code Vision hints, and color previews
to your Compose theming layer. Stop guessing where theme values come from - trace them instantly.

[Medium Eng](https://proandroiddev.com/87-results-in-find-usages-fixing-navigation-hell-in-jetpack-compose-326567cd3807)

[Medium Ukr](https://medium.com/@andrew.malitchuk/87-%D1%80%D0%B5%D0%B7%D1%83%D0%BB%D1%8C%D1%82%D0%B0%D1%82%D1%96%D0%B2-%D1%83-find-usages-%D0%B2%D0%B8%D1%80%D1%96%D1%88%D1%83%D1%94%D0%BC%D0%BE-%D0%BF%D1%80%D0%BE%D0%B1%D0%BB%D0%B5%D0%BC%D1%83-%D0%BD%D0%B0%D0%B2%D1%96%D0%B3%D0%B0%D1%86%D1%96%D1%97-%D0%B2-jetpack-compose-e919b7e96602)

![Demo](docs/gif/gif_demo_0.gif)

High-res [demo](docs/mov/mov_demo_0.mov).

## Installation

### Method 1: Marketplace (Recommended)

1. Open **Android Studio** -> **Settings/Preferences**.
2. Go to **Plugins** -> **Marketplace**.
3. Search for **"YACT"**.
4. Click **Install**.

### Method 2: Install from Disk (ZIP)

If you want to install a specific version manually:

1. Download the latest `yact-x.x.x.zip` from
   the [Releases page](https://github.com/andrew-malitchuk/yet-another-composition-tracer/releases).
2. Open **Settings/Preferences** in Android Studio.
3. Go to **Plugins**, click the **Gear Icon (⚙️)** in the top right.
4. Select **"Install Plugin from Disk..."**.
5. Choose the downloaded ZIP file.

## Features

* **Gutter Navigation for Definitions:** Click the gutter icon next to a `compositionLocalOf` or
  `staticCompositionLocalOf` declaration to jump to all `provides` sites.
* **Gutter Navigation for References:** Any identifier prefixed with `Local` gets a gutter icon linking to its
  provider locations.
* **Code Vision Lenses:** Inline hints above CompositionLocal declarations showing provider counts, and above theme
  class properties showing assignment counts. Click to navigate.
* **Color Swatches:** Inline gutter color previews for theme color references resolved from `Color(0x...)` values.
* **Go to Theme Assignment:** Press the hotkey to navigate from any theme property reference to its assignment sites.
  Shows a notification when no assignments are found.

## Usage

### 1. Gutter Icons

YACT automatically places gutter icons in the editor:

| Location                              | Icon Behavior                                            |
|:--------------------------------------|:---------------------------------------------------------|
| `compositionLocalOf { ... }` property | Click to navigate to all `provides` sites                |
| `Local*` reference in code            | Click to navigate to where the value is provided         |
| Theme color reference                 | Colored swatch showing the resolved `Color(0x...)` value |

### 2. Code Vision (Inline Hints)

Above relevant declarations, YACT shows clickable inline hints:

| Declaration Type                 | Hint Example    | Click Action                        |
|:---------------------------------|:----------------|:------------------------------------|
| CompositionLocal property        | `3 providers`   | Opens popup listing all providers   |
| Theme class property / parameter | `2 assignments` | Opens popup listing all assignments |

### 3. Go to Theme Assignment Action

Place the caret on any theme property reference and press the hotkey:

* **Windows/Linux:** <kbd>Ctrl</kbd> + <kbd>Shift</kbd> + <kbd>G</kbd>
* **macOS:** <kbd>Cmd</kbd> + <kbd>Option</kbd> + <kbd>G</kbd>

This searches for all assignment sites (named arguments and `provides` expressions) and either:

- Jumps directly if there is a single target.
- Opens a popup if multiple targets exist.
- Shows a balloon notification if no assignments are found.

### 4. Supported Patterns

YACT indexes and traces the following Compose patterns:

| Pattern                                   | Example                             |
|:------------------------------------------|:------------------------------------|
| Named arguments in constructor-like calls | `Palette(buttonHeight = 48.dp)`     |
| CompositionLocal `provides` expressions   | `LocalColors provides LightPalette` |
| Color constructors                        | `Color(0xFF6200EE)`                 |

### 5. Examples

**Tracing a CompositionLocal provider:**

```kotlin
// Definition - gutter icon appears here, Code Vision shows "2 providers"
val LocalColors = compositionLocalOf { LightColors }

// Provider site 1
CompositionLocalProvider(LocalColors provides LightColors) { ... }

// Provider site 2
CompositionLocalProvider(LocalColors provides DarkColors) { ... }
```

**Tracing theme property assignments:**

```kotlin
// Theme data class - Code Vision shows "2 assignments" above each property
data class Palette(
    val primaryColor: Color,    // 2 assignments
    val backgroundColor: Color, // 2 assignments
)

// Assignment site 1
val LightPalette = Palette(
    primaryColor = Color(0xFF6200EE),
    backgroundColor = Color(0xFFFFFFFF),
)

// Assignment site 2
val DarkPalette = Palette(
    primaryColor = Color(0xFFBB86FC),
    backgroundColor = Color(0xFF121212),
)
```

## Compatibility

| Requirement       | Version              |
|:------------------|:---------------------|
| IntelliJ Platform | 2024.3+ (build 243+) |
| Kotlin Plugin     | K1 and K2 modes      |
| JVM               | 21+                  |

## Feedback & Feature Requests

Have an idea for a new feature or found a bug?
Please [open an issue](https://github.com/andrew-malitchuk/yet-another-composition-tracer/issues) to suggest
improvements.

## Troubleshooting

Encountering issues while using YACT? Here are some common situations:

- **No gutter icons or Code Vision hints appear** - ensure the project has finished indexing (wait for the progress
  bar to complete). YACT relies on file-based indexes and is unavailable during dumb mode.
- **Color swatches not showing** - only `Color(0x...)` hex literals are currently supported. Named colors like
  `Color.Red` or multi-argument constructors are not yet indexed.
- **Shortcut conflict** - if <kbd>Ctrl</kbd> + <kbd>Shift</kbd> + <kbd>G</kbd> is already bound, rebind via
  **Settings** -> **Keymap** -> search for **"Go to Theme Assignment"**.

If you still need assistance, feel free
to [open an issue](https://github.com/andrew-malitchuk/yet-another-composition-tracer/issues).

## Contributing

I welcome contributions from the community to help improve YACT. Whether you want to report a bug,
suggest a new feature, or submit a pull request, follow the contribution guidelines outlined in the
project's repository. Together, we can make YACT even better.

## License

Apache 2.0 License

```
Copyright (c) [2026] [Andrew Malitchuk]

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```
