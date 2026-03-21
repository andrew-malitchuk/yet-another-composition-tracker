# action

User-triggered editor actions for navigating Compose theme property assignments.

## Overview

This package contains IntelliJ `AnAction` implementations that are bound to keyboard shortcuts
or menu items. Unlike providers (which run automatically during editor rendering), actions
are explicitly invoked by the user.

## Files

### `ThemeNavigationAction.kt`
Navigates from the identifier under the caret to all locations where that theme property
is assigned. Queries `ThemeProviderIndexQuery` for both `provides` expressions and named
argument assignments.

- **Shortcut**: `Ctrl+Shift+G`
- **Availability**: Kotlin files only, disabled during dumb mode (indexing)
- **Behavior**: Opens a popup if multiple targets exist, or jumps directly for a single target.
  Shows a balloon notification when no assignments are found.

The search runs on a background thread with a progress indicator. PSI references are stored
as `SmartPsiElementPointer`s to survive potential PSI invalidation between the background
search and the EDT navigation callback.

## Registration

Actions are registered in:
```
src/main/resources/META-INF/plugin.xml
```

Under the `<actions>` section with keyboard shortcut bindings. The action is also added
to the **Navigate** menu (`GoToMenu`) under the **YACT** group.
