# VS Code Look for Apache NetBeans

A plugin for **Apache NetBeans** (tested with NetBeans 31, FlatLaf Dark and Light) that makes the IDE look and work
like Visual Studio Code. It is not a VS Code extension: it installs into NetBeans as an NBM.

![NetBeans with VS Code Look, dark](docs/media/overview-dark.png)

| Side bar views | Command palette |
| --- | --- |
| ![Explorer, Search, Source Control, Plugins](docs/media/side-bar.gif) | ![Commands and files in the palette](docs/media/command-palette.gif) |

| Source Control | Search |
| --- | --- |
| ![Changes as a folder tree](docs/media/source-control.png) | ![Search results with line numbers](docs/media/search.png) |

| Options | Options, light |
| --- | --- |
| ![All NetBeans options as a tree](docs/media/options.png) | ![All NetBeans options as a tree, light](docs/media/options-light.png) |

| Light theme | Source Control, light |
| --- | --- |
| ![NetBeans with VS Code Look, light](docs/media/overview-light.png) | ![Changes as a folder tree, light](docs/media/source-control-light.png) |

The pictures are made by `gradlew :vscode-look:demo` in a fresh NetBeans.

## What it adds

- **Theme**: VS Code Dark Modern and Light 2026 colors for FlatLaf, Dark+ / Light+ editor syntax colors.
- **Activity bar and side bar**: Explorer, Search, Source Control, Debugging, Services, Plugins. Sections can be
  collapsed, resized, reordered, and dragged onto the activity bar to form their own view.
- **Explorer**: projects with Git branch, sorting by name, last touched, project type, path or
  open order. Files open and show their classes, functions and keys; files that belong together, like package.json and
  package-lock.json, are in one another.
- **Source Control**: changes as a list or a folder tree, stage / unstage / discard, all NetBeans Git actions in the
  section menu, and a graph of the commits with their branches. A branch with commits of its own can become a pull request
  on GitHub, into the branch it split off.
- **Focus mode**: the class, method or block at the cursor keeps its colors, the rest is dim. In every language: where
  NetBeans has no code folding, as in Go or C#, the indentation tells what belongs together.
- **Commit of the line**: behind the line of the cursor, who changed it last, when, and the message, as in VS Code. Over it,
  a card with the whole message, author, date, changed files and lines, and links to the changes and to GitHub.
- **Notifications as toasts**: at the bottom right of the window, at most three, until closed; Show Details opens the
  Notifications. Exceptions of the IDE are among them.
- **Editor tabs**: pin one in its context menu, and it stays at the left and open; a dot in place of the cross says a file is
  not saved.
- **Floating Navigator** (Ctrl+Alt+F12): the content of NetBeans' Navigator in a window of its own, with a field that filters
  while typing.
- **Workspace colors** (*View › Workspace Color…*): title bar and activity bar of a window in a color of its own, by hand or
  for every project automatically.
- **Language mode** of an open file, as in VS Code: from the status bar, a Markdown file can be HTML without reopening it (name and MIME type shown);
  syntax colors and code completion follow at once, other files keep their own.
- **Terminal card**: over a terminal's name, its process ID, command line and shell integration, with its environment and
  details.
- **Sticky scroll** in every tree: the parents of the first row stay at the top while scrolling.
- **Hand cursor** over everything clickable: buttons, drop-downs, tabs, list and tree rows.
- **Undo delete**: a file deleted in the side bar comes back from a notification within 30 seconds (adjustable).
- **Find in Projects** (Ctrl+Shift+F) opens the side bar search, with NetBeans' scopes (open, main, current project, selection, folders).
- **Dark and light** without a restart, and a **zoom** for the whole IDE (Alt+Shift with +, -, 0).
- **Search**: results as a folder tree with file icons and line numbers.
- **Command palette**, **burger menu** instead of the menu bar, integrated **terminal**.
- **Project windows**: open a project in its own window with activity bar, side bar, editors, a panel below and one at
  the right, each window with its own Output, Terminal and Notifications.
- **Viewing modes** like IntelliJ's: full screen, distraction-free, zen, presentation and compact; buttons in the title bar
  hide the side bar, the panel, the right panel, or everything but the editor.
- **Editor outline**: the file in small at the right of every editor, in exactly its colors, with a preview next to the
  mouse.
- **Options** as a tree of all NetBeans option pages.

Every part can be switched in *Tools › Options › Appearance › VS Code Look*.

Uninstalling or deactivating the plugin restores the original NetBeans look.

## Install

Download the `.nbm` from the releases and install it in NetBeans with *Tools › Plugins › Downloaded › Add Plugins…*.
Restart NetBeans once after the first install.

## Build

The module builds inside [netbeans-plugin-collection](https://github.com/Chris2011/netbeans-plugin-collection)
(`ide/vscode-look`):

```
gradlew :vscode-look:build        # unit tests and NBM
gradlew :vscode-look:e2e          # end-to-end checks in a real NetBeans
```

## Third-party parts

- Icons: [Material Symbols](https://fonts.google.com/icons) by Google, Apache License 2.0.
- [tree-sitter](https://tree-sitter.github.io) with its Kotlin binding and grammars, MIT (HCL: Apache License 2.0), see
  [grammars](grammars/README.md).
- [pty4j](https://github.com/JetBrains/pty4j) (EPL 1.0) and [JediTerm](https://github.com/JetBrains/jediterm) (LGPL 3.0)
  by JetBrains.

## More

- [SPEC.md](SPEC.md): full specification and test status (German).
- [EXTENDING.md](EXTENDING.md): how other plugins add views to the activity bar and the explorer (German).
