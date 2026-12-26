package io.github.chris2011.netbeans.plugins.vscodelook;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Windows;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar;
import io.github.chris2011.netbeans.plugins.vscodelook.e2e.E2EScenario;
import io.github.chris2011.netbeans.plugins.vscodelook.menu.BurgerMenu;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.CommandIndex;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.FileIndex;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.Palette;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteKeys;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NbWindows;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBarWindows;
import io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalStore;
import io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalWindow;
import io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalProfiles;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.RoundedPanes;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.ThemeInstaller;
import io.github.chris2011.netbeans.plugins.vscodelook.titlebar.WindowTitle;

import javax.swing.SwingUtilities;
import org.openide.modules.ModuleInstall;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/** Installs theme, activity bar and side bar on start; deactivating or uninstalling restores the previous state. */
public final class Installer extends ModuleInstall {

    private static final java.util.logging.Logger LOG = java.util.logging.Logger.getLogger(Installer.class.getName());
    private static long startNanos;

    /**
     * Startup without a visible re-layout: the window system tells its listeners after loading the layout and before
     * the main window is shown ({@link org.openide.windows.WindowSystemListener#afterLoad}); the look is put in place
     * there. "UI ready" only finishes what was not possible yet (e.g. a menu bar still being built) and starts the
     * background work. Every step is idempotent and timed (messages.log, "VS Code Look ready").
     */
    @Override
    public void restored() {
        startNanos = System.nanoTime();
        io.github.chris2011.netbeans.plugins.vscodelook.startup.FastStart.install();
        ThemeInstaller.installOnce();
        RoundedPanes.install(); // before the window system builds its panes
        step("theme", io.github.chris2011.netbeans.plugins.vscodelook.theme.ThemeSwitch::install, new StringBuilder());
        step("zoom", io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom::install, new StringBuilder());
        step("compact mode", io.github.chris2011.netbeans.plugins.vscodelook.viewmode.CompactMode::install, new StringBuilder());
        step("sticky scroll", io.github.chris2011.netbeans.plugins.vscodelook.common.StickyScroll::install, new StringBuilder());
        step("hand cursor", io.github.chris2011.netbeans.plugins.vscodelook.common.HandCursor::install, new StringBuilder());
        io.github.chris2011.netbeans.plugins.vscodelook.settings.SettingsRegistry.terminalProfiles = TerminalProfiles::names;
        WindowManager.getDefault().addWindowSystemListener(EARLY);
        LOG.info(() -> "VS Code Look module started in " + (System.nanoTime() - startNanos) / 1_000_000 + " ms");
        WindowManager.getDefault().invokeWhenUIReady(() -> {
            setUp("UI ready", false);
            WindowManager.getDefault().removeWindowSystemListener(EARLY);
            step("terminals", TerminalStore::restoreMain, new StringBuilder());
            step("quick editor", io.github.chris2011.netbeans.plugins.vscodelook.quick.QuickEditorSetup::install, new StringBuilder());
            // build the palette indexes in the background, so the first Ctrl+P / Shift Shift is fast
            org.openide.util.RequestProcessor.getDefault().post(CommandIndex::warmUp, 5000, Thread.MIN_PRIORITY);
            step("fast start", () -> io.github.chris2011.netbeans.plugins.vscodelook.startup.FastStart.uiReady(FileIndex.INSTANCE::get),
                    new StringBuilder());
            step("e2e", E2EScenario::runIfRequested, new StringBuilder());
            step("demo", io.github.chris2011.netbeans.plugins.vscodelook.e2e.DemoScenario::runIfRequested, new StringBuilder());
        });
    }

    private static final org.openide.windows.WindowSystemListener EARLY = new org.openide.windows.WindowSystemListener() {
        @Override
        public void beforeLoad(org.openide.windows.WindowSystemEvent event) {
        }

        @Override
        public void afterLoad(org.openide.windows.WindowSystemEvent event) {
            if (SwingUtilities.isEventDispatchThread()) {
                setUp("window system loaded", true);
            } else {
                SwingUtilities.invokeLater(() -> setUp("window system loaded", true));
            }
        }

        @Override
        public void beforeSave(org.openide.windows.WindowSystemEvent event) {
        }

        @Override
        public void afterSave(org.openide.windows.WindowSystemEvent event) {
        }
    };

    /** The look on the main window; {@code early}: before it is shown, parts that are not possible yet are skipped. */
    static void setUp(String when, boolean early) {
        StringBuilder times = new StringBuilder();
        if (early) {
            step("activity bar", ActivityBar::tryInstall, times);
        } else {
            step("activity bar", ActivityBar::install, times);
        }
        step("side bar windows", NbWindows::replace, times);
        step("branch", io.github.chris2011.netbeans.plugins.vscodelook.project.BranchLabel::install, times);
        step("palette keys", PaletteKeys::install, times);
        step("compact menu", BurgerMenu.Mode::install, times);
        step("window title", WindowTitle::install, times);
        step("rounded editor panes", RoundedPanes::installEditors, times);
        step("project windows", io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows::listen, times);
        step("last touched projects", io.github.chris2011.netbeans.plugins.vscodelook.explorer.LastTouched::install, times);
        step("tool bar icons", io.github.chris2011.netbeans.plugins.vscodelook.titlebar.ToolbarIcons::install, times);
        step("viewing modes", io.github.chris2011.netbeans.plugins.vscodelook.viewmode.ViewModes::install, times);
        step("pinned tabs", io.github.chris2011.netbeans.plugins.vscodelook.tabs.PinnedTabs::install, times);
        step("recent files", io.github.chris2011.netbeans.plugins.vscodelook.palette.RecentFiles::install, times);
        step("unsaved tabs", io.github.chris2011.netbeans.plugins.vscodelook.tabs.UnsavedTabs::install, times);
        step("workspace colors", io.github.chris2011.netbeans.plugins.vscodelook.theme.WorkspaceColors::install, times);
        step("submenu way back", io.github.chris2011.netbeans.plugins.vscodelook.menu.SubMenuReturn::install, times);
        LOG.info(() -> "VS Code Look ready (" + when + ") " + (System.nanoTime() - startNanos) / 1_000_000
                + " ms after module start:" + times);
    }

    private static void step(String name, Runnable r, StringBuilder times) {
        long t = System.nanoTime();
        try {
            r.run();
        } catch (RuntimeException | LinkageError ex) {
            LOG.log(java.util.logging.Level.WARNING, "VS Code Look: " + name + " failed", ex);
        }
        times.append(' ').append(name).append(' ').append((System.nanoTime() - t) / 1_000_000).append(" ms;");
    }

    @Override
    public void close() { // IDE exit: keep the terminals for the next start, end their shells
        TerminalStore.end();
        io.github.chris2011.netbeans.plugins.vscodelook.settings.JsonPreferences.get().flush();
        io.github.chris2011.netbeans.plugins.vscodelook.plugins.PendingPlugins.applyOnRestart(
                org.openide.modules.Places.getUserDirectory());
    }

    @Override
    public void uninstalled() {
        SwingUtilities.invokeLater(() -> {
            PaletteKeys.uninstall();
            TopComponent terminal = Windows.opened(TerminalWindow.ID);
            if (terminal instanceof TerminalWindow) {
                ((TerminalWindow) terminal).panel.killAll();
                terminal.close();
            }
            RoundedPanes.uninstall();
            io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows.unlisten();
            io.github.chris2011.netbeans.plugins.vscodelook.explorer.LastTouched.uninstall();
            Windows.reset();
            WindowTitle.uninstall();
            io.github.chris2011.netbeans.plugins.vscodelook.viewmode.ViewModes.uninstall();
            io.github.chris2011.netbeans.plugins.vscodelook.viewmode.CompactMode.uninstall();
            io.github.chris2011.netbeans.plugins.vscodelook.theme.ThemeSwitch.uninstall();
            io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom.uninstall();
            io.github.chris2011.netbeans.plugins.vscodelook.common.StickyScroll.uninstall();
            io.github.chris2011.netbeans.plugins.vscodelook.common.HandCursor.uninstall();
            io.github.chris2011.netbeans.plugins.vscodelook.titlebar.ToolbarIcons.uninstall();
            io.github.chris2011.netbeans.plugins.vscodelook.menu.SubMenuReturn.uninstall();
            io.github.chris2011.netbeans.plugins.vscodelook.tabs.PinnedTabs.uninstall();
            io.github.chris2011.netbeans.plugins.vscodelook.tabs.UnsavedTabs.uninstall();
            io.github.chris2011.netbeans.plugins.vscodelook.palette.RecentFiles.uninstall();
            io.github.chris2011.netbeans.plugins.vscodelook.theme.WorkspaceColors.uninstall();
            io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.SectionHeader.uninstallHover();
            BurgerMenu.Mode.uninstall();
            if (Palette.current() != null) {
                Palette.current().close();
            }
            ActivityBar.uninstall();
            io.github.chris2011.netbeans.plugins.vscodelook.project.BranchLabel.uninstall();
            TopComponent sideBar = Windows.opened(SideBar.ID);
            if (sideBar != null) {
                sideBar.close();
            }
            SideBarWindows.restoreModes();
            NbWindows.restore();
        });
        io.github.chris2011.netbeans.plugins.vscodelook.quick.QuickEditorSetup.uninstall();
        ThemeInstaller.restoreOriginal();
    }
}
