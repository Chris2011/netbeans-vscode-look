package io.github.chris2011.netbeans.plugins.vscodelook.settings;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * All user settings, grouped by category, in display order (SPEC.md 2e.3). Categories are the objects of
 * settings.json and the nodes of the tree in the options page. Other preference keys (expanded sections, order,
 * layout, selected repository) are UI state and go to the "state" object of settings.json.
 */
public final class SettingsRegistry {

    /** settings.json object for keys that are not settings. */
    public static final String STATE = "state";

    /** Category id to its title. */
    public static final Map<String, String> CATEGORIES = new LinkedHashMap<>();
    public static final List<SettingDef> ALL = new ArrayList<>();

    /** Choices of the terminal profile setting, filled by the terminal (detecting shells is slow). */
    public static Supplier<Map<String, String>> terminalProfiles = LinkedHashMap::new;

    static {
        CATEGORIES.put("sideBar", "Side Bar");
        CATEGORIES.put("explorer", "Explorer");
        CATEGORIES.put("titleBar", "Title Bar");
        CATEGORIES.put("sourceControl", "Source Control");
        CATEGORIES.put("keyboard", "Keyboard");
        CATEGORIES.put("projects", "Projects");
        CATEGORIES.put("terminal", "Terminal");
        CATEGORIES.put("view", "View");
        CATEGORIES.put("outline", "Editor Outline");

        bool("sideBar", Settings.MULTIPLE_VIEWS, false, "Several Views at Once",
                "Show several side bar views stacked instead of one at a time.");
        add(new SettingDef("sideBar", "activityBar", "activityBar.shown", SettingDef.Type.BOOLEAN, "true", "Activity Bar",
                "The icons at the left edge of every window.", null));
        add(new SettingDef("explorer", "fileStructure", "explorer.fileStructure", SettingDef.Type.BOOLEAN, "true", "Classes and Functions in Files",
                "Files open in the tree and show their classes, methods, keys and the like.", null));
        add(new SettingDef("explorer", "fileNesting", "explorer.fileNesting", SettingDef.Type.BOOLEAN, "true", "File Nesting",
                "Files that belong to another one are shown in it: package-lock.json in package.json, the CSS in its SCSS file.", null));
        add(new SettingDef("explorer", "fileNestingRules", io.github.chris2011.netbeans.plugins.vscodelook.structure.FileNesting.RULES,
                SettingDef.Type.TEXT, io.github.chris2011.netbeans.plugins.vscodelook.structure.FileNesting.DEFAULT_RULES, "File Nesting Rules",
                "\"file: files in it\", separated by \";\". * is any text; $1 is what * was in the first file.", null));
        add(new SettingDef("explorer", "undoDelete", io.github.chris2011.netbeans.plugins.vscodelook.explorer.UndoDelete.KEY,
                SettingDef.Type.BOOLEAN, "true", "Undo Delete",
                "After a file or folder of an open project is deleted, a notification offers it back for some seconds.", null));
        number("explorer", "undoDeleteSeconds", io.github.chris2011.netbeans.plugins.vscodelook.explorer.UndoDelete.SECONDS, "30",
                "Undo Delete Time", "Seconds the notification of a delete offers the file back.", "10", "15", "30", "60", "120", "300");
        choice("explorer", "sortProjects", "explorer.projects.sort", "name", "Sort Projects By", "Order of the projects in the Explorer.",
                "name", "Name", "touched", "Last Touched", "type", "Project Type", "path", "Path", "open", "Open Order");
        choice("sourceControl", "sortRepositories", "scm.repositories.sort", "discovery", "Sort Repositories By",
                "Order of the repositories.", "discovery", "Discovery Time", "name", "Name", "path", "Path");
        choice("sideBar", "sortPlugins", "plugins.sort", "name", "Sort Plugins By", "Order of the lists in the Plugins view.",
                "name", "Name", "downloads", "Downloads", "added", "Recently Added", "enabled", "Enabled First", "disabled", "Disabled First");
        add(new SettingDef("sourceControl", "viewAsTree", "scm.changes.viewAsTree", SettingDef.Type.BOOLEAN, "true", "Changes as Tree",
                "Changed files in their folders; off: in one list.", null));
        add(new SettingDef("view", "stickyScroll", io.github.chris2011.netbeans.plugins.vscodelook.common.StickyScroll.KEY,
                SettingDef.Type.BOOLEAN, "true", "Sticky Scroll in Trees",
                "While a tree scrolls, the parents of its first row stay at the top, as in VS Code.", null));
        add(new SettingDef("view", "stickyScrollEditor", io.github.chris2011.netbeans.plugins.vscodelook.focus.EditorSticky.KEY,
                SettingDef.Type.BOOLEAN, "true", "Sticky Scroll in Editors",
                "The first lines of the class, method and blocks at the top of an editor stay there; a click goes to one.", null));
        add(new SettingDef("view", "notificationToasts", io.github.chris2011.netbeans.plugins.vscodelook.panel.Toasts.KEY,
                SettingDef.Type.BOOLEAN, "true", "Notifications as Toasts",
                "New notifications at the bottom right of the window, at most three, until closed. Off: NetBeans' balloon.", null));
        add(new SettingDef("sourceControl", "lineBlame", io.github.chris2011.netbeans.plugins.vscodelook.scm.LineBlame.KEY, SettingDef.Type.BOOLEAN,
                "true", "Commit of the Line", "Behind the line of the cursor: who changed it last, when, and the message of the commit.", null));
        add(new SettingDef("sourceControl", "graph", "scm.graph", SettingDef.Type.BOOLEAN, "true", "Graph",
                "The commits with their branches as a section of Source Control. Takes effect with the next start.", null));
        choice("sourceControl", "graphBranches", "scm.graph.branches", "auto", "Branches in the Graph",
                "Which commits the graph shows.", "auto", "Current and Remote Branch", "all", "All Branches");
        add(new SettingDef("sourceControl", "installedGit", "scm.installedGit", SettingDef.Type.BOOLEAN, "true", "Installed Git",
                "Changes are read with the installed git: much faster in large repositories. Off: NetBeans' Git library.", null));
        choice("titleBar", "menu", Settings.MENU, Settings.MENU_BURGER, "Menu",
                "How the title bar shows the menus. With …, as many as fit beside the search box, the others behind the button.",
                Settings.MENU_BURGER, "☰ Button", Settings.MENU_OVERFLOW, "Menu Bar with …", Settings.MENU_FULL, "All Menus");
        bool("projects", io.github.chris2011.netbeans.plugins.vscodelook.startup.FastStart.KEY, true, "Fast Start",
                "Folders the index knows are compared with it after the start, projects with open files first; a JAR of a project "
                + "that is not open is read instead of its sources; TextMate languages are set up only when they changed. "
                + "Takes effect with the next start.");
        bool("view", io.github.chris2011.netbeans.plugins.vscodelook.quick.QuickEditorSetup.KEY, false, "Quick Editor for Windows",
                "A small editor that opens a file at once while NetBeans is closed: in the Explorer of Windows right-click a file, "
                + "Open with, NetBeans Quick Editor. Its button starts the IDE with the file; while NetBeans runs, files go there.");
        bool("keyboard", Settings.KEYS_VSCODE, true, "Palette Keys",
                "Ctrl+P (files), Ctrl+Shift+P (commands) and Ctrl+I (everywhere) open the palette.");
        bool("keyboard", Settings.KEYS_SHIFT_SHIFT, true, "Shift Shift",
                "Pressing Shift twice opens Search Everywhere.");
        bool("titleBar", "layoutButtons", true, "Layout Buttons",
                "Side bar, panel, right panel and editor only, at the right of the title bar.");
        bool("titleBar", "themeButton", true, "Dark / Light Button",
                "Switches between the dark and the light theme, at the right of the title bar.");
        add(new SettingDef("view", "colorTheme", io.github.chris2011.netbeans.plugins.vscodelook.theme.ColorThemes.KEY, SettingDef.Type.CHOICE, "",
                "Color Theme", "Colors of the whole IDE: VS Code's, or a theme of FlatLaf. Text in the editor stays dark or light as it is with VS Code's.",
                io.github.chris2011.netbeans.plugins.vscodelook.theme.ColorThemes::choices));
        number("view", "zoom", "zoom", "100", "IDE Zoom", "Size of the whole IDE in percent: fonts, rows, bars, editors, terminals.",
                "70", "80", "90", "100", "110", "125", "150", "175", "200");
        add(new SettingDef("titleBar", "largeIcons", "toolbarIcons.large", SettingDef.Type.BOOLEAN, "true", "Large Tool Bar Icons",
                "24 pixels instead of 16 (always 16 in the Compact Mode).", null));
        bool("titleBar", "submenuWayBack", true, "Keep Submenus Open",
                "An open submenu stays open while the mouse passes other items on its way back.");
        choice("view", "workspaceColors", io.github.chris2011.netbeans.plugins.vscodelook.theme.WorkspaceColors.KEY, "auto", "Workspace Colors",
                "Title bar and activity bar of a window in a color of its project. View, Workspace Color… chooses one for a window.",
                "off", "Only Chosen Ones", "auto", "Every Window");
        add(new SettingDef("view", "workspaceColorsMain", io.github.chris2011.netbeans.plugins.vscodelook.theme.WorkspaceColors.MAIN, SettingDef.Type.BOOLEAN, "true",
                "Workspace Color of the Main Window", "Off: the main window never has a color, only the other project windows.", null));
        bool("view", "compactMode", false, "Compact Mode",
                "Lower rows and smaller icons for small screens; tabs, menus and fields follow with the next start.");
        bool("view", "roundedPanes", true, "Rounded Panes",
                "Windows are cards with round corners. Takes effect with the next start.");
        number("view", "distractionFreeColumns", "viewModes.columns", "120", "Distraction-Free Text Width",
                "Characters in a line of the centered text (Distraction-Free and Zen Mode).", "80", "100", "120", "140", "160");
        number("view", "presentationFont", "viewModes.presentationFont", "24", "Presentation Font Size",
                "Size of the editor font in the Presentation Mode.", "18", "20", "24", "28", "32", "40");
        bool("view", io.github.chris2011.netbeans.plugins.vscodelook.focus.FocusMode.KEY, false, "Focus Mode",
                "The part of the code at the cursor (class, method, block) keeps its colors; the rest is dim.");
        add(new SettingDef("view", "focusModeColor", io.github.chris2011.netbeans.plugins.vscodelook.focus.FocusMode.COLOR, SettingDef.Type.TEXT, "",
                "Focus Mode Color", "Color of the dim code as #RRGGBB; empty: made from the colors of the editor.", null));
        add(new SettingDef("outline", "shown", "outline.shown", SettingDef.Type.BOOLEAN, "true", "Show the Outline",
                "The file in small at the right of every editor; a click scrolls there.", null));
        add(new SettingDef("outline", "preview", "outline.preview", SettingDef.Type.BOOLEAN, "true", "Preview",
                "A box next to the mouse shows that part of the file.", null));
        add(new SettingDef("outline", "colored", "outline.colored", SettingDef.Type.BOOLEAN, "true", "Syntax Colors",
                "The outline in exactly the colors of the editor; off: in one color.", null));
        number("outline", "width", "outline.width", "90", "Width", "Width of the outline in pixels.",
                "60", "90", "120", "160");
        Map<String, String> openIn = new LinkedHashMap<>();
        openIn.put("", "Ask");
        openIn.put("THIS_WINDOW", "This Window");
        openIn.put("ADD", "Add to Workspace");
        openIn.put("NEW_WINDOW", "New Window");
        add(new SettingDef("projects", "openProjectChoice", "openProjectChoice", SettingDef.Type.CHOICE, "",
                "Open Project In", "Where Open Project opens a project while another one is open.", () -> openIn));
        add(new SettingDef("terminal", "defaultProfile", "terminal.defaultProfile", SettingDef.Type.CHOICE, "",
                "Default Profile", "The shell a new terminal starts with (empty: the first one found).", () -> {
                    Map<String, String> m = new LinkedHashMap<>();
                    m.put("", "Automatic");
                    terminalProfiles.get().forEach(m::put);
                    return m;
                }));
        add(new SettingDef("terminal", "shellInName", "terminal.shellInName", SettingDef.Type.BOOLEAN, "true",
                "Shell in the Name", "Terminals are named \"project (shell)\"; off: only the project.", null));
        add(new SettingDef("terminal", "restore", "terminal.restore", SettingDef.Type.BOOLEAN, "true",
                "Restore Terminals", "Terminals come back after a restart with their last 100 lines, which are kept as plain "
                + "text in the user directory; off: nothing is kept.", null));
        add(new SettingDef("terminal", "sshHosts", "terminal.sshHosts", SettingDef.Type.TEXT, "",
                "SSH Hosts", "Remembered hosts (user@host, comma separated); each becomes a terminal profile.", null));
    }

    private SettingsRegistry() {
    }

    private static void bool(String category, String key, boolean def, String title, String description) {
        add(new SettingDef(category, key, key, SettingDef.Type.BOOLEAN, String.valueOf(def), title, description, null));
    }

    private static void number(String category, String name, String key, String def, String title, String description,
            String... values) {
        choice(category, name, key, def, title, description,
                java.util.Arrays.stream(values).flatMap(v -> java.util.stream.Stream.of(v, v)).toArray(String[]::new));
    }

    /** {@code choices}: value, label, value, label... */
    private static void choice(String category, String name, String key, String def, String title, String description,
            String... choices) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < choices.length; i += 2) {
            m.put(choices[i], choices[i + 1]);
        }
        add(new SettingDef(category, name, key, SettingDef.Type.CHOICE, def, title, description, () -> m));
    }

    private static void add(SettingDef def) {
        ALL.add(def);
    }

    public static List<SettingDef> inCategory(String category) {
        List<SettingDef> list = new ArrayList<>();
        for (SettingDef d : ALL) {
            if (d.category.equals(category)) {
                list.add(d);
            }
        }
        return list;
    }

    /** The default of an option that is on or off. */
    public static boolean isOnByDefault(String key) {
        SettingDef d = byKey(key);
        return d != null && Boolean.parseBoolean(d.defaultValue);
    }

    public static SettingDef byKey(String key) {
        for (SettingDef d : ALL) {
            if (d.key.equals(key)) {
                return d;
            }
        }
        return null;
    }

    public static SettingDef byName(String category, String name) {
        for (SettingDef d : ALL) {
            if (d.category.equals(category) && d.name.equals(name)) {
                return d;
            }
        }
        return null;
    }
}
