# VS Code Look for Apache NetBeans

> [!IMPORTANT]
> **This repository has moved.** VS Code Look is now part of the
> [NetBeans plugin collection](https://github.com/Chris2011/netbeans-plugin-collection/tree/main/ide/vscode-look): development, issues and
> releases go on there. This repository gets no more updates.
>
> - Download: [releases of vscode-look](https://github.com/Chris2011/netbeans-plugin-collection/releases?q=vscode-look)
> - Report a problem: [issues](https://github.com/Chris2011/netbeans-plugin-collection/issues)

A plugin for **Apache NetBeans** (tested with NetBeans 31, FlatLaf Dark and Light) that makes the IDE look and work
like Visual Studio Code. It is not a VS Code extension: it installs into NetBeans as an NBM.

![NetBeans with VS Code Look, dark](docs/media/overview-dark.png)

| Side bar views | Command palette |
| --- | --- |
| ![Explorer, Search, Source Control, Plugins](docs/media/side-bar.gif) | ![Commands and files in the palette](docs/media/command-palette.gif) |

| Source Control | Search |
| --- | --- |
| ![Changes of a file, and the files of a commit in the graph](docs/media/source-control.gif) | ![Search results with line numbers](docs/media/search.png) |

| Dark and light without a restart | Themes of FlatLaf |
| --- | --- |
| ![The switch from dark to light and back](docs/media/theme-switch.gif) | ![Arc, Cobalt 2, Dracula, Nord, One Dark](docs/media/color-themes.gif) |

| A second project in a window of its own |
| --- |
| ![Open Project asks: this window or a new one](docs/media/project-window.gif) |

| Quick Editor: a file at once, without the IDE |
| --- |
| ![Folding, completion, tabs and search in the Quick Editor](docs/media/quick-editor.gif) |

| Project groups | A color for each window |
| --- | --- |
| ![Groups with their projects in the Explorer](docs/media/project-groups.png) | ![Title bar and activity bar in several colors](docs/media/workspace-colors.gif) |

| Pinned editor tabs | Focus mode |
| --- | --- |
| ![A tab moves into the pinned area](docs/media/editor-tabs.gif) | ![Only the method at the cursor keeps its colors](docs/media/focus-mode.gif) |

| Go to Symbol in Editor | Commit of the line |
| --- | --- |
| ![Members of the file, filtered while typing](docs/media/go-to-symbol.gif) | ![Who changed the line, with a card](docs/media/line-commit.gif) |

| Classes and functions in the Explorer | Navigator |
| --- | --- |
| ![A file opens in the Explorer, a click goes to the method](docs/media/file-structure.gif) | ![Members filtered while typing; the view follows the editor](docs/media/navigator.gif) |

| Terminal | Sticky scroll |
| --- | --- |
| ![A link to a line, a split terminal, its card](docs/media/terminal.gif) | ![Class, method and blocks stay at the top, parents in trees, too](docs/media/sticky-scroll.gif) |

| Editor outline | Language of an open file |
| --- | --- |
| ![The preview next to the outline, a click goes there](docs/media/editor-outline.gif) | ![A text file becomes HTML, with its colors and completion](docs/media/language-mode.gif) |

| Notifications | Plugins |
| --- | --- |
| ![Toasts, and Show Details](docs/media/notifications.gif) | ![The page of a plugin](docs/media/plugin-page.gif) |

| Menus | Viewing modes and zoom |
| --- | --- |
| ![One button, as many as fit, all of them](docs/media/menus.gif) | ![Side bar and panel hidden, distraction-free, zoom](docs/media/view-modes.gif) |

| Undo delete | Options |
| --- | --- |
| ![A deleted file comes back from a notification](docs/media/undo-delete.gif) | ![All NetBeans options as a tree](docs/media/options.png) |

The pictures are made by `gradlew :vscode-look:demo` in a fresh NetBeans.

## What it adds

- **Theme**: VS Code Dark Modern and Light 2026 colors for FlatLaf, Dark+ / Light+ editor syntax colors.
- **Activity bar and side bar**: Explorer, Search, Source Control, Debugging, Services, Plugins. Sections can be
  collapsed, resized, reordered, and dragged onto the activity bar to form their own view. Right-click the bar to choose
  what it shows.
- **Explorer**: projects with Git branch, sorting by name, last touched, project type, path or
  open order. Files open and show their classes, functions and keys; files that belong together, like package.json and
  package-lock.json, are in one another.
- **Source Control**: changes as a list or a folder tree, stage / unstage / discard on the row under the mouse,
  ignore in its menu, all NetBeans Git actions in the section menu, and a graph of the commits with their branches. A branch with commits of its own can become a pull request
  on GitHub, into the branch it split off.
- **Focus mode**: the class, method or block at the cursor keeps its colors, the rest is dim. In every language: where
  NetBeans has no code folding, as in Go or C#, the indentation tells what belongs together.
- **Commit of the line**: behind the line of the cursor, who changed it last, when, and the message, as in VS Code. Over it,
  a card with the whole message, author, date, changed files and lines, and links to the changes and to GitHub.
- **Notifications as toasts**: at the bottom right of the window, at most three, until closed; Show Details opens the
  Notifications. Exceptions of the IDE are among them; one in a project window shows only there.
- **Editor tabs**: pin one in its context menu, and it stays open, in an area of its own at the left; a dot in place of the cross
  says a file is not saved. The area stays while the other tabs scroll if an option of *Document Tabs*, such as the folder
  name, is on; with NetBeans' plain tabs it scrolls along.
- **Go to Symbol in Editor** (Ctrl+Alt+F12 or Ctrl+Shift+F12): the members of the file in the middle of the window. Typing filters by
  letters in their order (`bs` finds `baseSize`) and marks them, Enter goes there and closes the list, Escape only closes it.
- **Navigator** as a view of the side bar like the others: it follows the editor, has the same search in a field with Enter and
  arrow keys,
  and its section can be dragged into another view.
- **Project groups**: a section of the Explorer with every group and its projects. A project can be in several groups;
  a group can be empty, have projects that are not open, and be duplicated. *Workspace*, always there, has all open projects of
  the window. Select projects and choose *Project Groups* in their menu, or *File › Project Groups…* for the whole workspace.
  *Open Group* makes a group the workspace (the notification restores the one before), *Add to Workspace* adds it, and it can
  open in a window of its own.
- **New window**: an empty project window (Ctrl+Shift+Alt+N, or the button in the header of Projects) to open projects in.
- **Workspace colors** (*View › Workspace Color…*): title bar and activity bar of each window have a color of their own, by hand
  or from the project; the main window can stay without one. The window shows a color while the mouse is over it in the menu.
- **Language mode** of an open file, as in VS Code: from the status bar, a Markdown file can be HTML without reopening it (icon, name and MIME type shown);
  syntax colors and code completion follow at once, other files keep their own.
- **Untitled files** (*File › New Untitled File*, Ctrl+Alt+N), as in VS Code: an empty editor at once. It finds the language of pasted
  or typed code and keeps it until you choose another. The text is kept by itself, also over a restart; Ctrl+S makes a real file of it.
- **Terminal card**: over a terminal's name, its process ID, command line and shell integration, with its environment and
  details.
- **Sticky scroll** in every tree and editor: the parents of the first row, or the first lines of the class, method and blocks
  at the top of the editor, stay there while scrolling; a click goes to one. *View › Appearance › Sticky Scroll* switches it for
  editors.
- **Links in the terminal**: Ctrl+Click opens web addresses in the browser and files in the editor, at the line a compiler names.
- **Terminals come back** after a restart: names, shells, folders, splits and the last 100 lines of output. The shells start anew.
  The output is kept as plain text in the user directory; *Restore Terminals* in the options switches that off.
- **Git branch** at the left of the status bar of every window; a click switches to another one.
- **Plugins** with their downloads, sorted by name, downloads, age or state; a click opens the page of a plugin, where it can be
  installed, updated, disabled and deleted. The numbers come from the Apache NetBeans Plugin Portal, read at most once a day.
- **Hand cursor** over everything clickable: buttons, drop-downs, tabs, list and tree rows, the status bar.
- **Undo delete**: a file deleted in the side bar comes back from a notification within 30 seconds (adjustable).
- **Find in Projects** (Ctrl+Shift+F) opens the side bar search, with NetBeans' scopes (open, main, current project, selection, folders).
- **Color themes**: besides VS Code's, 52 themes that come with FlatLaf (Arc, Dracula, Nord, One Dark, Solarized, Material and
  more), chosen in the options (with a preview of each) or the palette, without a restart. Editors keep the dark or light syntax colors.
- **Dark and light** without a restart, and a **zoom** for the whole IDE (Alt+Shift with +, -, 0).
- **Search**: results as a folder tree with file icons and line numbers.
- **Command palette**: Ctrl+P shows the open and the recently closed files; typing finds open files first, then those of the
  selected project, then all others, and a name as typed before one that only has its letters. Ctrl+Shift+P has the commands.
- **Smooth scrolling of editor tabs** with a touchpad or wheel, when they have an option of *Document Tabs*.
- **Quick Editor** (Windows; *Options › View › Quick Editor for Windows*): NetBeans' editor in a small program of its own for
  "Open with": it shows a file in one or two seconds while NetBeans is closed, with your colors and keys, line numbers, folding,
  search, outline and completion from the words and symbols of the file. There is one window with a tab for each file; its button
  starts the IDE with the selected one.
- **Fast Start** (*Options › Projects › Fast Start*, on): the IDE is ready before every source folder was compared with its
  index; that happens afterwards, projects with open files first. The JAR of a project that is not open is read instead of
  its sources, and TextMate languages are set up only when they changed.
- **Menus** as you like: behind one ☰ button, as many as fit beside the search box with the others behind **…**, or all of
  them (*Options › Appearance › VS Code Look › Title Bar*). Integrated **terminal**.
- **Project windows**: open a project in its own window with activity bar, side bar, editors and a panel below with its
  own Output, Terminal and Notifications; drag their tabs to the right for a second panel. Without an open file it shows
  the same as the main window.
- **Viewing modes** like IntelliJ's: full screen, distraction-free, zen, presentation and compact; buttons in the title bar
  hide the side bar, the panel, the right panel, or everything but the editor.
- **Editor outline**: the file in small at the right of every editor, in exactly its colors, with a preview with line
  numbers next to the mouse.
- **Options** as a tree of all NetBeans option pages, with one search over all of them.

Every part can be switched in *Tools › Options › Appearance › VS Code Look*.

Uninstalling or deactivating the plugin restores the original NetBeans look.

## Install

Download the `.nbm` from the [releases of the collection](https://github.com/Chris2011/netbeans-plugin-collection/releases?q=vscode-look) and install it in NetBeans with *Tools › Plugins › Downloaded › Add Plugins…*.
Restart NetBeans once after the first install.

## Build

In the [NetBeans plugin collection](https://github.com/Chris2011/netbeans-plugin-collection), folder `ide/vscode-look`:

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
- Color themes from [FlatLaf IntelliJ Themes Pack](https://github.com/JFormDesigner/FlatLaf/tree/main/flatlaf-intellij-themes),
  most of them MIT or Apache License 2.0; the license of each is
  [next to it](src/main/resources/io/github/chris2011/netbeans/plugins/vscodelook/theme/flatlaf).

## More

- [SPEC.md](SPEC.md): full specification and test status (German).
- [EXTENDING.md](EXTENDING.md): how other plugins add views to the activity bar and the explorer (German).
