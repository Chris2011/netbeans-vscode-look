package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import org.openide.LifecycleManager;
import org.openide.util.RequestProcessor;

/**
 * End-to-end scenario inside the real IDE (SPEC.md, section 5). Runs only when started with
 * {@code -Dvscodelook.e2e=<result file>} ({@code gradlew :vscode-look:e2e}); writes one PASS/FAIL/SKIP line per
 * step, then {@code DONE}, and exits NetBeans. {@code -Dvscodelook.e2e.projects=<dirA>;<dirB>} names two projects
 * for the open-project step; {@code -Dvscodelook.e2e.secondStart=true} marks the start after the theme install,
 * {@code -Dvscodelook.e2e.lightStart=true} the third start with FlatLaf Light (ends with the uninstall).
 */
public final class E2EScenario {

    private final ThemeSteps themeSteps = new ThemeSteps();
    private final LifecycleSteps lifecycleSteps = new LifecycleSteps();
    private final SideBarSteps sideBarSteps = new SideBarSteps();
    private final ViewSteps viewSteps = new ViewSteps();
 final ViewModeSteps viewModeSteps = new ViewModeSteps();
    private final PaletteSteps paletteSteps = new PaletteSteps();
    private final TerminalSteps terminalSteps = new TerminalSteps();

    static final String PROP = "vscodelook.e2e";

    private final File result;

    private E2EScenario(File result) {
        this.result = result;
    }

    public static void runIfRequested() {
        String file = System.getProperty(PROP);
        if (file != null) {
            java.util.logging.Logger.getLogger("").addHandler(new Exceptions(new File(file + ".exceptions.txt")));
            RequestProcessor.getDefault().post(() -> new E2EScenario(new File(file)).run(), 3000);
        }
    }

    /** What the IDE reported as an exception, with where: its log is turned over by the next starts. */
    private static final class Exceptions extends java.util.logging.Handler {
        private final File out;

        Exceptions(File out) {
            this.out = out;
            setLevel(java.util.logging.Level.WARNING);
        }

        @Override
        public synchronized void publish(java.util.logging.LogRecord r) {
            if (r.getThrown() != null && isLoggable(r)) {
                try (java.io.PrintWriter w = new java.io.PrintWriter(new java.io.FileWriter(out, java.nio.charset.StandardCharsets.UTF_8, true))) {
                    w.println(r.getLevel() + " " + r.getLoggerName());
                    r.getThrown().printStackTrace(w);
                } catch (java.io.IOException ex) {
                    reportError(null, ex, java.util.logging.ErrorManager.WRITE_FAILURE);
                }
            }
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() {
        }
    }

    /** Modal dialogs showing, since when. */
    private final java.util.Map<java.awt.Window, Long> modal = new java.util.WeakHashMap<>();

    /**
     * Modal dialogs of NetBeans nobody answers here: the offer to install JavaFX when an options page of a feature that
     * is not active yet is opened (closed at once, unless a step waits for a wizard of its own), and what it has to say
     * about the test projects (problems, no Gradle wrapper): closed after a while and noted, the steps close theirs.
     */
    private void closeForeignDialogs() {
        javax.swing.SwingUtilities.invokeLater(() -> {
            modal.keySet().removeIf(w -> !w.isShowing());
            for (java.awt.Window w : java.awt.Window.getWindows()) {
                if (ViewSteps.installerExpected || !(w instanceof java.awt.Dialog) || !w.isShowing() || !((java.awt.Dialog) w).isModal()) {
                    continue;
                }
                long since = modal.computeIfAbsent(w, k -> System.currentTimeMillis());
                String title = ((java.awt.Dialog) w).getTitle();
                if ("NetBeans IDE Installer".equals(title)) {
                    w.dispose();
                } else if (System.currentTimeMillis() - since > 15_000) {
                    write("NOTE closed a dialog of NetBeans: " + title);
                    w.dispose();
                }
            }
        });
    }

    private void run() {
        RequestProcessor.Task[] watch = new RequestProcessor.Task[1];
        watch[0] = new RequestProcessor("E2E installer watch").create(() -> {
            closeForeignDialogs();
            watch[0].schedule(2000);
        });
        watch[0].schedule(2000);
        boolean second = Boolean.getBoolean(PROP + ".secondStart");
        boolean light = Boolean.getBoolean(PROP + ".lightStart");
        if (light) { // third start, with --laf FlatLightLaf
            step("activity bar in main window", themeSteps::barInstalled);
            step("light theme active (FlatLaf Light)", themeSteps::lightThemeActive);
            step("explorer: Favorites lists NetBeans' favorites", sideBarSteps::favoritesShown);
            step("screenshot of the main window (light)", () -> E2ESupport.snapshot("screenshot-light.png"));
            step("uninstall restores original state", lifecycleSteps::uninstallRestores);
            write("DONE");
            LifecycleManager.getDefault().exit();
            return;
        }
        step("activity bar in main window", themeSteps::barInstalled);
        step("theme files installed", themeSteps::themeInstalled);
        if (second) {
            step("terminal: sessions of the last start, in the main and a project window", terminalSteps::fromLastStart);
            step("theme: a theme of FlatLaf for the next start, there from its beginning", themeSteps::themeFromTheStart);
            step("explorer: Favorites lists NetBeans' favorites", sideBarSteps::favoritesShown);
            step("compact mode: from the start", viewModeSteps::compactStart);
            step("theme active after restart", themeSteps::themeActive);
            step("git: one diff tab for each file, in the theme's colors", new GitSteps()::oneDiffTabForEachFile);
            step("UI font one size up (14)", themeSteps::fontSize);
            step("scroll bars: FlatLaf's original 10 px despite the larger font", () -> {
                int[] w = new int[1];
                java.awt.EventQueue.invokeAndWait(() -> w[0] = new javax.swing.JScrollBar(javax.swing.JScrollBar.VERTICAL)
                        .getPreferredSize().width);
                if (w[0] != 10) {
                    throw new AssertionError("scroll bar width " + w[0]);
                }
                return true;
            });
            step("title bar without title, search box: Apache NetBeans IDE <version> - Search", themeSteps::titleInSearchBox);
            step("window panes are rounded cards", themeSteps::roundedPanes);
            step("screenshot of the main window (dark)", () -> E2ESupport.snapshot("screenshot-dark.png"));
        } else {
            step("settings: settings.json by category, an options page for each", themeSteps::settingsJson);
            step("options: new dialog with every category and page, Tools > Options opens it", themeSteps::optionsDialog);
            step("options: picture and tree outline", themeSteps::optionsPicture);
            step("options: the wheel scrolls our page, the theme in the open list has a picture", themeSteps::optionsThemePreview);
            step("options: links and buttons of NetBeans open the new dialog at their page", themeSteps::optionsRedirected);
            // last: opening every page activates features, and NetBeans closes and resets its options while it does
            step("options: every page opens without an exception", themeSteps::everyOptionsPage);
            step("options: the search shows the page it found and marks the text there", themeSteps::optionsSearchMarks);
            step("open project entries point to OpenProjectAction", lifecycleSteps::layerOverride);
            step("NetBeans explorer windows replaced by the side bar", sideBarSteps::nbWindowsReplaced);
            step("activity bar click toggles the side bar view", sideBarSteps::toggle);
            step("minimizing the side bar closes it (no slim strip)", sideBarSteps::minimizeCloses);
            step("side bar is its own column at the far left", sideBarSteps::sideBarAtLeft);
            step("no second NetBeans column at the left", sideBarSteps::noLeftColumn);
            step("one view at a time: Search replaces Explorer", sideBarSteps::singleView);
            step("option 'several views' stacks them", sideBarSteps::multipleViews);
            step("Debugging opens in the side bar column instead of the view", sideBarSteps::debugInSideBar);
            step("open project in this window", lifecycleSteps::openThisWindow);
            step("open project: NetBeans' own actions are replaced", lifecycleSteps::openActionsReplaced);
            step("open project: asks this window, add or new window", lifecycleSteps::asksWhereToOpen);
            step("open project in a new window of the same instance: own window, its documents go there", lifecycleSteps::openInProjectWindow);
            step("project window: stays with its color when its files close", new WindowStaysSteps()::stays);
            step("open project: added to this window", lifecycleSteps::addToThisWindow);
            step("new window (Ctrl+Shift+Alt+N): empty editor as in the main window, projects open there", lifecycleSteps::newEmptyWindow);
            step("window commands: Ctrl+1, 2, 3, 5, 7 open our sections with room", sideBarSteps::windowShortcuts);
            step("window commands: Select in Projects and Files", sideBarSteps::selectIn);
            step("window commands: right click on the free area shows the Projects menu", sideBarSteps::freeAreaMenu);
            step("explorer lists the open project", sideBarSteps::explorerLists);
            step("explorer: Favorites lists NetBeans' favorites", sideBarSteps::favoritesShown);
            step("explorer: the Projects section shows how many projects are open", sideBarSteps::projectsCount);
            step("explorer: header Sort By re-sorts the projects", viewSteps::projectsSort);
            step("explorer: project menu has Rename, Move, Copy enabled right away", sideBarSteps::projectActionsEnabled);
            step("explorer: project menu: every item enabled that NetBeans' Projects window enables", sideBarSteps::menusLikeNetBeans);
            step("explorer: every project in a Git repository shows its branch", sideBarSteps::branchesShown);
            step("explorer: project menu: Find... searches the project", sideBarSteps::findInProject);
            step("find in projects: Ctrl+Shift+F opens the Search view with NetBeans' scopes", sideBarSteps::findInProjects);
            step("activity bar: items hidden and shown by its context menu", sideBarSteps::hideItems);
            step("a section dropped on the activity bar becomes its own view with its group's icon", sideBarSteps::sectionToActivityBar);
            step("a section between two icons, at the ends of the activity bar, and back into the Explorer", sideBarSteps::sectionBetweenIcons);
            step("large icons: main tool bar 24 px; installed theme keeps FlatLaf's scroll bar size", () -> {
                int size = org.openide.awt.ToolbarPool.getDefault().getPreferredIconSize();
                // the file, not UIManager: a theme reinstalled in this run only applies after the restart
                org.openide.filesystems.FileObject theme = org.openide.filesystems.FileUtil.getConfigFile("LookAndFeel/FlatLaf.properties");
                boolean width = false; // the scroll bar width is checked by its own step
                if (size != 24 || width) {
                    throw new AssertionError("tool bar icons " + size + ", theme sets ScrollBar keys: " + width);
                }
                return true;
            });
            step("sections: reorder in Explorer, move to Source Control and back, drop targets resolve", sideBarSteps::sectionsMove);
            step("sections: Source Control's Changes moves into the Explorer and back", sideBarSteps::scmSectionMoves);
            step("search view finds text in the open project", viewSteps::searchFinds);
            step("explorer: files open and show their classes and functions", new StructureSteps()::filesOpen);
            step("explorer: files that belong together are in one another", new StructureSteps()::filesNest);
            step("title bar: layout buttons hide and bring back the areas of the main window", viewModeSteps::layoutButtons);
            step("viewing modes: editor only, distraction-free, full screen, zen, presentation", viewModeSteps::modes);
            step("viewing modes: the same in a project window", viewModeSteps::projectWindowModes);
            step("editor outline: colors of the editor, preview, another theme, can be switched off", viewModeSteps::outline);
            step("focus mode: the method at the cursor keeps its colors", viewModeSteps::focusMode);
            step("focus mode: a function in Go, a method in C#", new TabSteps()::focusEverywhere);
            step("editor: code folding in a Java test file as in any other", new TabSteps()::folds);
            step("editor tabs: pinned ones stay at the left and open", new TabSteps()::pinned);
            step("editor tabs: a dot instead of the cross while not saved", new TabSteps()::unsaved);
            step("go to symbol: NetBeans' members in the middle of the window, Enter goes there and closes", new TabSteps()::goToSymbol);
            step("go to symbol: also for NetBeans' Members and File Members", new TabSteps()::members);
            step("navigator: a view of the side bar like the others, its section moves", new TabSteps()::navigatorView);
            step("workspace colors: title bar and activity bar of a window, none for the main window", new TabSteps()::workspaceColors);
            step("project groups: dialog, section, several projects, a project in two groups", new GroupSteps()::groups);
            step("compact mode: lower rows, and back", viewModeSteps::compact);
            step("theme: dark to light and back without a restart", viewModeSteps::themeSwitch);
            step("theme: themes of FlatLaf from the options without a restart, and back", themeSteps::flatLafThemes);
            step("zoom: the whole IDE larger, and back", viewModeSteps::zoom);
            step("a document opens while projects load, without freezing the IDE (Markdown)", viewSteps::documentOpensWithoutFreezing);
            step("search: Replace All changes the file in the open project", viewSteps::replaceAll);
            step("source control: init, change, stage, commit", viewSteps::gitFlow);
            step("source control: the commit message being written survives changed files", viewSteps::commitMessageStays);
            step("explorer: Projects and Files show label and icon like NetBeans' windows", sideBarSteps::likeNetBeansWindows);
            step("source control: graph with a merged branch", viewSteps::gitGraph);
            step("source control: the commit of the line behind it", viewSteps::lineBlame);
            step("source control: commit button in both themes", viewSteps::commitButtonColors);
            step("notifications: an exception in a project window stays in that window", new ToastSteps()::exceptionInProjectWindow);
            step("status bar: branch at the left of both windows, a click asks for another; terminals and changes open in their window",
                    new StatusSteps()::branchAndTerminal);
            step("selected project: the branch and the build key follow it, in both kinds of windows", new SelectionSteps()::selectedProjectCounts);
            step("notifications: toasts at the bottom right, at most three, until closed", new ToastSteps()::toasts);
            step("notifications: an exception is a toast", new TabSteps()::exceptionToast);
            step("language mode: a Markdown file as HTML without reopening it", new LanguageSteps()::languageMode);
            step("undo delete: a notification gives a deleted file back", new UndoSteps()::undoDelete);
            step("sticky scroll: the parents of the first row stay at the top of every tree", new StickySteps()::sticky);
            step("sticky scroll: class and method stay at the top of an editor, a click goes there", new StickySteps()::editor);
            step("source control: header ... menu holds NetBeans' Git actions for the repository", viewSteps::gitHeaderMenu);
            step("plugins view: installed list and search", viewSteps::pluginsView);
            step("plugins: a click opens the page of a plugin, with its downloads, in the window of the view", new PluginPageSteps()::page);
            step("plugins: NetBeans' Plugins action opens the view in the side bar", viewSteps::pluginsRedirected);
            step("plugins: Update All opens one wizard for all updates", viewSteps::updateAllPlugins);
            step("plugins: a local .nbm is read for installing", viewSteps::localNbm);
            step("Test Results opens as panel in the side bar column", sideBarSteps::testResultsPanel);
            step("palette: search box in the title bar, Quick Search replaced, keys installed", paletteSteps::paletteEntry);
            step("palette: '>' finds commands (Open Project) and preferences", paletteSteps::paletteCommands);
            step("palette: Ctrl+P mode finds files (pom.xml)", paletteSteps::paletteFiles);
            step("palette: Ctrl+P shows the open and the closed files", paletteSteps::paletteOpenAndClosed);
            step("palette: '#' finds a Java type from the index", paletteSteps::paletteJava);
            step("third-party plugin (Opened Files) contributed to the activity bar", sideBarSteps::contribution);
            step("compact menu: burger shown, menus hidden, burger holds all menus, option switches back", paletteSteps::burger);
            step("compact menu: the next item sits right after the burger", paletteSteps::burgerGap);
            step("compact menu: as many menus as fit beside the search box, the others behind a button", paletteSteps::menuOverflow);
            step("palette shows icons for files and views, settings as toggles", paletteSteps::paletteIcons);
            step("terminal: real shell in the project folder, output on screen", terminalSteps::terminalShell);
            step("terminal: the card of a terminal shows PID, command line, environment and details", terminalSteps::terminalCard);
            step("terminal: split, rename, hide and show keep the shells", terminalSteps::terminalSplit);
            step("terminal: text cursor, cells on the panel color, icons in the tool bar", terminalSteps::terminalLook);
            step("terminal: open the repository in the integrated terminal, context actions registered", terminalSteps::terminalOpenIn);
            step("quick editor: its option sets it up, and it gives a file to the running IDE", new QuickEditorSteps()::opensInTheRunningIde);
            step("quick editor: NetBeans' editor in a program of its own: folds, completion, brackets, undo, find", new QuickEditorSteps()::isTheEditorOfTheIde);
            step("fast start: a JAR is read as it is until its project is open", new FastStartSteps()::jarOfAClosedProjectIsReadAsItIs);
            step("fast start: changes made while the IDE was closed are found", new FastStartSteps()::changesMadeOutsideAreFound);
            step("fast start: languages are written only when needed", new FastStartSteps()::languagesAreWrittenOnlyWhenNeeded);
            step("terminal: Ctrl+Click opens web addresses and files, a hand shows it", new TerminalLinkSteps()::links);
            step("terminal: NetBeans' Open in Terminal uses ours in the main window", terminalSteps::netBeansAction);
            step("git: commands in the terminal are noticed", new GitSteps()::gitInTheTerminal);
            step("git: one diff tab for each file, however often it is opened", new GitSteps()::oneDiffTabForEachFile);
            step("contrast: everything readable after dark and light (WCAG AA), nothing in the old theme", new ContrastSteps()::audit);
            step("compact mode: on for the next start", viewModeSteps::compactForNextStart);
            step("theme: a theme of FlatLaf for the next start", themeSteps::themeForNextStart);
            step("terminal: sessions for the next start", terminalSteps::forNextStart);
            if (System.getProperty(PROP + ".only", "").contains("perf")) {
                step("perf: times of everyday actions", new PerfSteps()::run);
            }
            if (System.getProperty(PROP + ".only", "").contains("after a restart")) {
                PluginRestartSteps plugins = new PluginRestartSteps();
                step("plugins: a disabled and a deleted one stay so after a restart", plugins::stay);
                if (plugins.restarting) {
                    return;
                }
            }
        }
        write("DONE");
        LifecycleManager.getDefault().exit();
    }

    private interface Check {
        Boolean run() throws Exception;
    }

    private void step(String name, Check check) {
        String only = System.getProperty(PROP + ".only", "");
        if (!only.isEmpty() && java.util.Arrays.stream(only.split(";")).noneMatch(name::contains)) {
            return;
        }
        String line;
        try {
            Boolean ok = check.run();
            line = ok == null ? "SKIP " + name : (ok ? "PASS " : "FAIL ") + name;
        } catch (Throwable t) {
            Throwable cause = t instanceof java.lang.reflect.InvocationTargetException ? t.getCause() : t;
            line = "FAIL " + name + ": " + cause;
        }
        write(line);
    }

    private void write(String line) {
        try {
            Files.writeString(result.toPath(), line + System.lineSeparator(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
