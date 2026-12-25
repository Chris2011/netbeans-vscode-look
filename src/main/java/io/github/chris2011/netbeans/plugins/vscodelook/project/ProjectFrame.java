package io.github.chris2011.netbeans.plugins.vscodelook.project;

import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityHost;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityItem;
import io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.debug.DebugView;
import io.github.chris2011.netbeans.plugins.vscodelook.menu.BurgerMenu;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.FileIndex;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.Palette;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteSearchBox;
import io.github.chris2011.netbeans.plugins.vscodelook.plugins.PluginsView;
import io.github.chris2011.netbeans.plugins.vscodelook.scm.ScmView;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.ViewStack;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.SectionLayout;
import io.github.chris2011.netbeans.plugins.vscodelook.viewmode.LayoutButtons;
import io.github.chris2011.netbeans.plugins.vscodelook.viewmode.ViewModes;
import io.github.chris2011.netbeans.plugins.vscodelook.viewmode.ViewWindow;
import java.awt.BorderLayout;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Map;
import java.util.WeakHashMap;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenuBar;
import javax.swing.JPanel;
import javax.swing.RootPaneContainer;
import javax.swing.SwingUtilities;
import org.openide.windows.Mode;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/**
 * The frame of a project window (SPEC.md 3), set up like the main window: menu bar with the burger menu (menus of its
 * own, made from the layer) and the search box (command palette over this window), tool bars of its own, activity bar
 * and side bar on the left, then the editors with the panel below and a second one at the right ({@link
 * ProjectLayout}: Output, Terminal and Notifications of this window), a status bar at the bottom. The side bar has the
 * same views and sections as the main window's, with contents of its own for this window's projects only ({@link
 * ProjectScope}); Debugging is a view of its own here (variables, call stack, ...). NetBeans' windows that exist once
 * (Test Results, Navigator, ...) are not offered here: nothing of the main window moves in. The frame is NetBeans' own
 * window of the separated mode; this adds to its content pane, like the activity bar of the main window.
 */
final class ProjectFrame implements ActivityHost {

    private static final Map<Window, ProjectFrame> FRAMES = new WeakHashMap<>();

    /** The close button was pressed: the window goes (not just its files). */
    boolean closing;
    private final StatusBar status;
    final ProjectLayout layout;
    private boolean disposed;

    final Mode mode;
    final Window window;
    final ActivityBar bar;
    final ProjectScope scope;
    private final ViewStack views;
    private final JPanel west = new JPanel(new BorderLayout());
    private final JPanel side = new JPanel(new BorderLayout());
    private final JLabel title = new JLabel();
    /** Between the side bar and the editors: drag to change the side bar's width. */
    private final JComponent sash = new JComponent() {
    };
    private int sideWidth = 280;

    private ProjectFrame(Mode mode, Window window, ProjectLayout layout) {
        this.mode = mode;
        this.window = window;
        this.scope = new ProjectScope(mode.getName());
        this.views = new ViewStack(scope);
        this.bar = new ActivityBar(this);
        this.status = new StatusBar(this);
        this.layout = layout;
    }

    /** The project window of an editor mode, or null. */
    static ProjectFrame ofMode(Mode mode) {
        for (ProjectFrame f : FRAMES.values()) {
            if (mode != null && f.mode.getName().equals(mode.getName())) { // NetBeans may make the mode again
                return f;
            }
        }
        return null;
    }

    boolean statusShowing() {
        return status.isShowing();
    }

    /** The project window {@code window} is, or whose dialog or popup it is, or null. */
    static ProjectFrame of(Window window) {
        for (Window w = window; w != null; w = w.getOwner()) { // dialogs and popups belong to their owner
            ProjectFrame f = FRAMES.get(w);
            if (f != null) {
                return f;
            }
        }
        return null;
    }

    static Iterable<ProjectFrame> all() {
        return new java.util.ArrayList<>(FRAMES.values());
    }

    /**
     * Gives the window of {@code tc} (a tab in a project window) its frame parts, once it is shown. Call on the EDT.
     */
    static void decorate(TopComponent tc, Mode mode) {
        Window w = SwingUtilities.getWindowAncestor(tc);
        if (w == null || !w.isDisplayable()) { // not shown yet: when it is
            tc.addHierarchyListener(new java.awt.event.HierarchyListener() {
                @Override
                public void hierarchyChanged(java.awt.event.HierarchyEvent e) {
                    if ((e.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED) != 0 && tc.isShowing()) {
                        tc.removeHierarchyListener(this);
                        decorate(tc, mode);
                    }
                }
            });
            return;
        }
        if (w == WindowManager.getDefault().getMainWindow() || FRAMES.containsKey(w) || !(w instanceof RootPaneContainer)) {
            return;
        }
        ProjectLayout layout = null;
        for (ProjectFrame old : all()) {
            if (old.mode.getName().equals(mode.getName())) { // NetBeans made the window again: output and shells move over
                layout = old.layout;
                old.disposeFrame();
            }
        }
        ProjectFrame frame = new ProjectFrame(mode, w, layout != null ? layout : new ProjectLayout());
        FRAMES.put(w, frame); // first: the views ask for their window while they are made
        if (!frame.install()) {
            FRAMES.remove(w);
        } else if (layout == null) {
            io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalStore.attach(mode.getName(), frame.layout.terminal);
        } else {
            ProjectScope.changed(); // the window made again gets its color, too
        }
    }

    private boolean install() {
        RootPaneContainer rpc = (RootPaneContainer) window;
        Container content = rpc.getContentPane();
        if (!(content.getLayout() instanceof BorderLayout)
                || ((BorderLayout) content.getLayout()).getLayoutComponent(BorderLayout.WEST) != null) {
            ActivityBar.LOG.warning("Project window has no free BorderLayout.WEST slot; no activity bar there");
            return false;
        }
        // menu bar as the main window's, made anew; the palette opens over this window
        buildMenuBar();
        io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings.prefs().addPreferenceChangeListener(burgerOption);
        rpc.getRootPane().setJMenuBar(menuBar);
        rpc.getRootPane().putClientProperty("JRootPane.titleBarShowTitle", false); // as in the main window
        tools = ProjectToolBar.create(scope, status.branch::selectedProject);
        if (tools != null && ((BorderLayout) content.getLayout()).getLayoutComponent(BorderLayout.NORTH) == null) {
            content.add(tools, BorderLayout.NORTH);
        }

        // like the tab row of the main side bar: title with the accent line, X closes
        title.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createEmptyBorder(0, 6, 0, 0),
                BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0,
                        Colors.color("ViewTab.underlineColor", "#0078D4", "#000000")),
                        BorderFactory.createEmptyBorder(7, 8, 6, 8))));
        javax.swing.JButton close = new javax.swing.JButton(ActivityIcons.text("close", 16));
        close.setToolTipText("Close");
        close.setFocusable(false);
        close.putClientProperty("JButton.buttonType", "toolBarButton");
        close.addActionListener(e -> {
            views.shown().forEach(views::hide);
            shownChanged();
        });
        JPanel header = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 0, 0));
        header.setOpaque(false);
        header.add(title);
        header.add(close);
        side.setOpaque(false);
        side.setBorder(new io.github.chris2011.netbeans.plugins.vscodelook.theme.RoundedPanes.CardBorder());
        side.add(header, BorderLayout.NORTH);
        side.add(views, BorderLayout.CENTER);
        side.setVisible(false);
        sash.setPreferredSize(new Dimension(4, 0));
        sash.setCursor(Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR));
        MouseAdapter drag = new MouseAdapter() {
            @Override
            public void mouseDragged(MouseEvent e) {
                sideWidth = Math.max(160, Math.min(800,
                        SwingUtilities.convertPoint(sash, e.getPoint(), sash.getParent()).x + sash.getWidth() / 2));
                west.revalidate();
            }
        };
        sash.addMouseMotionListener(drag);
        west.setOpaque(true);
        io.github.chris2011.netbeans.plugins.vscodelook.theme.LookRefresh.with(west,
                () -> west.setBackground(Colors.color("SideBar.background", "#181818", "#FAFAFD")));
        west.add(bar, BorderLayout.WEST);
        west.add(new JPanel(new BorderLayout()) {
            {
                setOpaque(false);
                add(side, BorderLayout.CENTER);
                add(sash, BorderLayout.EAST);
            }

            @Override
            public Dimension getPreferredSize() {
                return new Dimension(side.isVisible() ? sideWidth : 0, 0);
            }
        }, BorderLayout.CENTER);
        content.add(west, BorderLayout.WEST);
        java.awt.Component editors = ((BorderLayout) content.getLayout()).getLayoutComponent(BorderLayout.CENTER);
        if (editors != null) {
            content.remove(editors);
            layout.setEditors(editors);
            content.add(layout, BorderLayout.CENTER);
        }
        if (((BorderLayout) content.getLayout()).getLayoutComponent(BorderLayout.SOUTH) == null) {
            content.add(status, BorderLayout.SOUTH);
        }
        content.revalidate();
        ProjectWindows.updateEmptyEditor(mode);
        window.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                closing = true;
                SwingUtilities.invokeLater(() -> ProjectWindows.windowClosed(mode));
            }

            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
                if (closing) {
                    dispose();
                } else { // its last tab was dragged out: NetBeans shows the window again for the empty editor
                    SwingUtilities.invokeLater(ProjectWindows::updateEmptyEditors);
                }
            }
        });
        projectsChanged();
        if (scope.projects().length > 0 || !ProjectWindows.dirsOf(mode.getName()).isEmpty()) {
            show("explorer"); // like VS Code: a window with a folder starts with the explorer, an empty one without
        }
        return true;
    }

    private final JMenuBar menuBar = new JMenuBar();
    /** The menu option changed: this window follows the main window. */
    private final java.util.prefs.PreferenceChangeListener burgerOption = e -> {
        if (io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings.MENU.equals(e.getKey())) {
            SwingUtilities.invokeLater(this::buildMenuBar);
        }
    };

    private void buildMenuBar() {
        menuBar.removeAll();
        ProjectToolBar.fillMenuBar(menuBar, def -> {
            javax.swing.Action open = ProjectWindows.ownOpenAction(def, mode);
            return open != null ? open : ProjectCommands.menuAction(def, status.branch.selectedProject());
        });
        menuBar.add(new LayoutButtons(view));
        layout.changed = ViewModes::fireChange;
        layout.leaveEditorOnly = this::leaveEditorOnly;
        menuBar.revalidate();
        menuBar.repaint();
    }

    /** The layout buttons and viewing modes of this window. */
    final ViewWindow view = new ViewWindow() {
        private boolean editorOnly;
        private java.awt.Rectangle before;
        private int stateBefore;

        @Override
        public Window window() {
            return window;
        }

        @Override
        public boolean setEditorOnly(boolean on) {
            editorOnly = on;
            west.setVisible(!on);
            status.setVisible(!on);
            if (tools != null) {
                tools.setVisible(!on);
            }
            layout.setEditorOnly(on);
            return true;
        }

        @Override
        public boolean isEditorOnly() {
            return editorOnly;
        }

        /** Over the whole screen; a screen of its own (exclusive) would keep dialogs and menus behind it. */
        @Override
        public void setFullScreen(boolean on) {
            java.awt.Frame f = (java.awt.Frame) window;
            if (on) {
                stateBefore = f.getExtendedState();
                f.setExtendedState(java.awt.Frame.NORMAL);
                before = f.getBounds();
                f.setBounds(f.getGraphicsConfiguration().getBounds());
                f.toFront();
            } else if (before != null) {
                f.setBounds(before);
                f.setExtendedState(stateBefore);
                before = null;
            }
        }

        @Override
        public boolean isFullScreen() {
            return before != null;
        }

        @Override
        public JComponent editorHolder() {
            return layout.editorArea();
        }

        @Override
        public void toggle(Area area) {
            if (editorOnly) {
                leaveEditorOnly();
                return;
            }
            if (area != Area.LEFT) {
                layout.toggle(place(area));
            } else if (views.isEmpty()) {
                show("explorer");
            } else {
                side.setVisible(!side.isVisible());
                west.revalidate();
                ActivityBar.refresh();
            }
            ViewModes.fireChange();
        }

        @Override
        public boolean isVisible(Area area) {
            return !editorOnly && (area == Area.LEFT ? side.isVisible() : layout.isVisible(place(area)));
        }

        private ProjectLayout.Place place(Area area) {
            return area == Area.BOTTOM ? ProjectLayout.Place.BOTTOM : ProjectLayout.Place.RIGHT;
        }
    };
    private JComponent tools;

    /** Something else is to be shown: at once, the rest of the mode goes with it. */
    private void leaveEditorOnly() {
        if (view.isEditorOnly()) {
            view.setEditorOnly(false);
            ViewModes.set(view, null);
        }
    }

    @Override
    public io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalPanel terminal() {
        return layout.terminal;
    }

    /** Frame parts away (window closed or module uninstalled): nothing of this window listens any more. */
    void dispose() {
        if (!disposed) {
            disposeFrame();
            layout.dispose();
        }
    }

    private void disposeFrame() {
        disposed = true;
        try {
            io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings.prefs().removePreferenceChangeListener(burgerOption);
        } catch (IllegalArgumentException ex) {
            // not added: the frame was never set up
        }
        FRAMES.remove(window);
        bar.dispose();
        status.dispose();
        views.removeAll();
        SectionLayout.forget(scope);
        ScmView.dispose(scope);
        PluginsView.dispose(scope);
        FileIndex.dispose(scope);
        Palette.RECENT.removeIf(i -> i.isOf(scope));
    }

    /** The window's projects changed: title of the empty editor, status bar. */
    void projectsChanged() {
        String title = ProjectWindows.title(mode.getName());
        for (TopComponent tc : WindowManager.getDefault().getOpenedTopComponents(mode)) {
            if (tc instanceof EmptyEditor) {
                tc.setName(title);
                tc.setDisplayName(title);
            }
        }
        if (window instanceof java.awt.Frame) {
            ((java.awt.Frame) window).setTitle(title);
        }
        status.branch.refresh();
    }

    /** E2E: activity bar, burger, search box, side bar view, status bar, selected editor tab, offered items. */
    String report() {
        JMenuBar menus = ((RootPaneContainer) window).getRootPane().getJMenuBar();
        boolean burger = false;
        boolean search = false;
        for (java.awt.Component c : menus == null ? new java.awt.Component[0] : menus.getComponents()) {
            burger |= c instanceof BurgerMenu && c.isVisible();
            search |= c instanceof PaletteSearchBox;
        }
        TopComponent selected = mode.getSelectedTopComponent();
        return "bar=" + bar.isShowing() + " burger=" + burger + " search=" + search + " view=" + shownView()
                + " status=" + statusShowing() + " editor=" + (selected == null ? "-" : selected.getClass().getSimpleName())
                + " items=" + bar.topNames();
    }

    /**
     * E2E: the burger's menus once opened ("File, Edit, ..."), whether one of them is the main window's, and the
     * entries of File.
     */
    String menuReport() {
        JMenuBar menus = ((RootPaneContainer) window).getRootPane().getJMenuBar();
        BurgerMenu burger = null;
        for (java.awt.Component c : menus.getComponents()) {
            burger = c instanceof BurgerMenu ? (BurgerMenu) c : burger;
        }
        if (burger == null) {
            return "no burger";
        }
        burger.fill();
        javax.swing.JMenuBar main = BurgerMenu.Mode.mainMenuBar();
        java.util.List<java.awt.Component> mains = main == null ? java.util.List.of() : java.util.List.of(main.getComponents());
        java.util.List<String> names = new java.util.ArrayList<>();
        boolean borrowed = false;
        java.util.List<String> file = java.util.List.of();
        for (java.awt.Component c : burger.getMenuComponents()) {
            if (c instanceof javax.swing.JMenu) {
                javax.swing.JMenu m = (javax.swing.JMenu) c;
                names.add(m.getText());
                borrowed |= mains.contains(m);
                if ("File".equals(m.getText())) {
                    for (javax.swing.event.MenuListener l : m.getMenuListeners()) {
                        l.menuSelected(new javax.swing.event.MenuEvent(m));
                    }
                    file = io.github.chris2011.netbeans.plugins.vscodelook.menu.LayerMenus.texts(m);
                }
            }
        }
        burger.restore();
        // the main window's menus, in the same order, and its File menu (NetBeans builds a menu when its popup is asked)
        java.util.List<String> mainNames = new java.util.ArrayList<>();
        java.util.List<String> mainFile = java.util.List.of();
        for (java.awt.Component c : mains) {
            if (c instanceof javax.swing.JMenu && !(c instanceof BurgerMenu)) {
                javax.swing.JMenu m = (javax.swing.JMenu) c;
                mainNames.add(m.getText());
                if ("File".equals(m.getText())) {
                    m.getPopupMenu();
                    for (javax.swing.event.MenuListener l : m.getMenuListeners()) {
                        l.menuSelected(new javax.swing.event.MenuEvent(m));
                    }
                    mainFile = io.github.chris2011.netbeans.plugins.vscodelook.menu.LayerMenus.texts(m);
                }
            }
        }
        return "menus=" + names + " borrowed=" + borrowed + " file=" + file
                + (names.equals(mainNames) ? " sameMenus" : " main menus=" + mainNames)
                + (file.equals(mainFile) ? " sameFile" : " main file=" + mainFile);
    }

    // ---- side bar of this window -------------------------------------------------------------------

    String shownView() {
        return views.isEmpty() || !side.isVisible() ? null : views.shown().get(0);
    }

    /** The views changed: title, side bar gone when nothing is left in it. */
    private void shownChanged() {
        title.setText(views.title());
        side.setVisible(!views.isEmpty());
        west.revalidate();
        west.repaint();
        ViewModes.fireChange();
        ActivityBar.refresh();
    }

    void sectionsMoved() {
        views.sectionsMoved();
        shownChanged();
    }

    // ---- ActivityHost --------------------------------------------------------------------------------

    /** The view of this window for an item: its own view, or ours instead of NetBeans' Debugging window. */
    private static String viewOf(ActivityItem item) {
        return item.viewId != null ? item.viewId : DEBUGGING.equals(item.windowId) ? DebugView.ID : null;
    }

    /** NetBeans' Debugging window: here the view {@link DebugView} of this window. */
    private static final String DEBUGGING = "debuggingView";

    /** NetBeans' other windows exist once, in the main window: not here (nothing of it moves in). */
    @Override
    public boolean offers(ActivityItem item) {
        return item.windowId == null || DEBUGGING.equals(item.windowId);
    }

    @Override
    public boolean isActive(ActivityItem item) {
        String view = viewOf(item);
        return view != null && views.shows(view);
    }

    @Override
    public void activate(ActivityItem item, Object source) {
        String view = viewOf(item);
        if (view == null) {
            ActivityBar.runAction(item, source);
        } else if (views.shows(view)) {
            views.hide(view);
            shownChanged();
        } else {
            show(view);
        }
    }

    @Override
    public int badge(ActivityItem item) {
        if ("scm".equals(item.viewId)) {
            return ScmView.changeCount(scope);
        }
        if ("explorer".equals(item.viewId)) {
            return ActivityBar.unsaved(scope);
        }
        return item.badge == null ? 0 : item.badge.getAsInt();
    }

    @Override
    public boolean isShowing(String view) {
        return views.shows(view);
    }

    @Override
    public void show(String view) {
        leaveEditorOnly();
        if (!views.shows(view) && views.show(view)) {
            shownChanged();
        }
    }

    @Override
    public void searchFor(String text) {
        show("search");
        views.searchFor(text);
    }

    @Override
    public void searchIn(String include) {
        show("search");
        views.searchIn(include);
    }

    /**
     * The branch and the project commands follow the nodes. With no file open the empty editor takes them, too, so all
     * menus and shortcuts work on them; a file keeps its own.
     */
    @Override
    public void select(org.openide.nodes.Node[] nodes) {
        status.branch.select(nodes);
        TopComponent tc = mode.getSelectedTopComponent();
        if (tc instanceof EmptyEditor) {
            tc.setActivatedNodes(nodes);
        }
    }
}
