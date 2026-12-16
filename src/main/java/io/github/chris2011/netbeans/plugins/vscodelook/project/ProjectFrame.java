package io.github.chris2011.netbeans.plugins.vscodelook.project;

import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityHost;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityItem;
import io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Windows;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.menu.BurgerMenu;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.FileIndex;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.Palette;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteSearchBox;
import io.github.chris2011.netbeans.plugins.vscodelook.plugins.PluginsView;
import io.github.chris2011.netbeans.plugins.vscodelook.scm.ScmView;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.ViewStack;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.SectionLayout;
import java.awt.BorderLayout;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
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
 * The frame of a project window (SPEC.md 3), set up like the main window: menu bar with the burger menu (NetBeans'
 * menus) and the search box (command palette over this window), the main window's visible tool bars, activity bar and
 * side bar on the left, then the editors with the panel below and a second one at the right ({@link ProjectLayout}:
 * Output, Terminal and Notifications of this window), a status bar at the bottom. The side bar has the same views and
 * sections as the main window's, with contents of its own for this project only ({@link ProjectScope}). Other NetBeans windows
 * exist once and only in areas of NetBeans' window system (Debugging, Test Results, Search Results, ...); used from
 * here they go to the panel window docked below this one, a second separated mode. The frame is NetBeans' own window of the separated mode; this adds to its
 * content pane, like the activity bar of the main window.
 */
final class ProjectFrame implements ActivityHost {

    private static final Map<Window, ProjectFrame> FRAMES = new WeakHashMap<>();

    /** The close button was pressed: the window goes (not just its files). */
    boolean closing;
    /** Height of the panel window below (user-sized). */
    private int panelHeight = 260;
    private Window panelWindow;
    private boolean placing;
    private final StatusBar status;
    final ProjectLayout layout;
    private boolean disposed;
    private final Map<ProjectLayout.Place, javax.swing.JToggleButton> layoutButtons
            = new java.util.EnumMap<>(ProjectLayout.Place.class);
    private javax.swing.JToggleButton sideButton;

    final Mode mode;
    final File dir;
    final Window window;
    final ActivityBar bar;
    final ProjectScope scope;
    private final ViewStack views;
    private final JPanel west = new JPanel(new BorderLayout());
    private final JPanel side = new JPanel(new BorderLayout());
    private final JLabel title = new JLabel();
    /** Right edge of the side bar: drag to change its width. */
    private final JComponent sash = new JComponent() {
    };
    private int sideWidth = 280;

    private ProjectFrame(Mode mode, File dir, Window window, ProjectLayout layout) {
        this.mode = mode;
        this.dir = dir;
        this.window = window;
        this.scope = new ProjectScope(dir);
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

    // ---- panel window, docked below -----------------------------------------------------------------

    /** Where the panel window goes: right below this window, as wide as it. */
    java.awt.Rectangle panelBounds() {
        java.awt.Rectangle b = window.getBounds();
        return new java.awt.Rectangle(b.x, b.y + b.height, b.width, panelHeight);
    }

    /** Docks the panel window (once shown) below this one and keeps it there when this window moves or resizes. */
    void attachPanel() {
        Mode panel = WindowManager.getDefault().findMode(mode.getName() + ProjectWindows.PANEL);
        TopComponent[] open = panel == null ? new TopComponent[0] : WindowManager.getDefault().getOpenedTopComponents(panel);
        Window w = open.length == 0 ? null : SwingUtilities.getWindowAncestor(open[0]);
        if (w == null || w == window || w == WindowManager.getDefault().getMainWindow()) {
            if (open.length > 0) {
                SwingUtilities.invokeLater(this::attachPanel); // its window is made a moment later
            }
            return;
        }
        if (w != panelWindow) {
            panelWindow = w;
            w.addComponentListener(new java.awt.event.ComponentAdapter() {
                @Override
                public void componentResized(java.awt.event.ComponentEvent e) {
                    if (!placing) {
                        panelHeight = Math.max(80, w.getHeight()); // the user changed the panel's height
                    }
                }
            });
            // fit both on the screen: this window gives up height for the panel
            java.awt.Rectangle screen = window.getGraphicsConfiguration().getBounds();
            java.awt.Rectangle b = window.getBounds();
            int over = b.y + b.height + panelHeight - (screen.y + screen.height);
            if (over > 0 && b.height - over > 300) {
                window.setSize(b.width, b.height - over);
            }
        }
        placePanel();
    }

    private void placePanel() {
        if (panelWindow != null && panelWindow.isShowing()) {
            placing = true;
            try {
                panelWindow.setBounds(panelBounds());
            } finally {
                placing = false;
            }
        }
    }

    boolean statusShowing() {
        return status.isShowing();
    }

    /** The panel window (tests, E2E). */
    Window panelWindow() {
        return panelWindow;
    }

    /** The project window {@code window} is, or whose panel window, dialog or popup it is, or null. */
    static ProjectFrame of(Window window) {
        for (Window w = window; w != null; w = w.getOwner()) { // dialogs and popups belong to their owner
            ProjectFrame f = FRAMES.get(w);
            if (f != null) {
                return f;
            }
            for (ProjectFrame each : FRAMES.values()) {
                if (each.panelWindow == w) {
                    return each;
                }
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
    static void decorate(TopComponent tc, Mode mode, File dir) {
        Window w = SwingUtilities.getWindowAncestor(tc);
        if (w == null || !w.isDisplayable()) { // not shown yet: when it is
            tc.addHierarchyListener(new java.awt.event.HierarchyListener() {
                @Override
                public void hierarchyChanged(java.awt.event.HierarchyEvent e) {
                    if ((e.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED) != 0 && tc.isShowing()) {
                        tc.removeHierarchyListener(this);
                        decorate(tc, mode, dir);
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
            if (old.dir.equals(dir)) { // NetBeans made a new window for the project: panel, output and shells move over
                layout = old.layout;
                old.disposeFrame();
            }
        }
        ProjectFrame frame = new ProjectFrame(mode, dir, w, layout != null ? layout : new ProjectLayout());
        FRAMES.put(w, frame); // first: the views ask for their window while they are made
        if (!frame.install()) {
            FRAMES.remove(w);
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
        // menu bar: burger (NetBeans' menus) and the search box; the palette opens over this window
        JMenuBar menus = new JMenuBar();
        BurgerMenu burger = new BurgerMenu();
        burger.setVisible(true); // a project window has no NetBeans menus of its own
        menus.add(burger);
        ProjectToolBar.menuBarExtras().forEach(menus::add);
        menus.add(new PaletteSearchBox());
        layoutButtons(menus);
        rpc.getRootPane().setJMenuBar(menus);
        rpc.getRootPane().putClientProperty("JRootPane.titleBarShowTitle", false); // as in the main window
        JComponent tools = ProjectToolBar.create();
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
                sideWidth = Math.max(160, Math.min(800, SwingUtilities.convertPoint(sash, e.getPoint(), side).x));
                west.revalidate();
            }
        };
        sash.addMouseMotionListener(drag);
        side.add(sash, BorderLayout.EAST);
        west.setOpaque(true);
        west.setBackground(Colors.color("SideBar.background", "#181818", "#FAFAFD"));
        west.add(bar, BorderLayout.WEST);
        west.add(new JPanel(new BorderLayout()) {
            {
                setOpaque(false);
                add(side, BorderLayout.CENTER);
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
                if (closing) { // else the last file closed: NetBeans shows the window again for the empty editor
                    dispose();
                }
            }

            @Override
            public void windowActivated(java.awt.event.WindowEvent e) {
                status.refreshBranch();
            }
        });
        window.addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentMoved(java.awt.event.ComponentEvent e) {
                placePanel();
            }

            @Override
            public void componentResized(java.awt.event.ComponentEvent e) {
                placePanel();
            }
        });
        show("explorer"); // like VS Code: a new window starts with the explorer
        return true;
    }

    /** Right of the search box, as in VS Code: show or hide the side bar, the panel and the right panel. */
    private void layoutButtons(JMenuBar menus) {
        sideButton = toggle("layout-left", "Toggle Side Bar", () -> {
            if (views.isEmpty()) {
                show("explorer");
            } else {
                side.setVisible(!side.isVisible());
                west.revalidate();
                ActivityBar.refresh();
            }
        });
        menus.add(sideButton);
        for (ProjectLayout.Place p : ProjectLayout.Place.values()) {
            javax.swing.JToggleButton b = toggle(p == ProjectLayout.Place.BOTTOM ? "layout-bottom" : "layout-right",
                    p == ProjectLayout.Place.BOTTOM ? "Toggle Panel" : "Toggle Right Panel", () -> layout.toggle(p));
            layoutButtons.put(p, b);
            menus.add(b);
        }
        layout.changed = this::updateLayoutButtons;
        updateLayoutButtons();
    }

    private javax.swing.JToggleButton toggle(String icon, String tip, Runnable r) {
        javax.swing.JToggleButton b = new javax.swing.JToggleButton(ActivityIcons.text(icon, 18));
        b.setToolTipText(tip);
        b.setFocusable(false);
        b.putClientProperty("JButton.buttonType", "toolBarButton");
        b.addActionListener(e -> {
            r.run();
            updateLayoutButtons();
        });
        return b;
    }

    private void updateLayoutButtons() {
        layoutButtons.forEach((p, b) -> b.setSelected(layout.isVisible(p)));
        sideButton.setSelected(side.isVisible());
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
        updateLayoutButtons();
        ActivityBar.refresh();
    }

    void sectionsMoved() {
        views.sectionsMoved();
        shownChanged();
    }

    // ---- ActivityHost --------------------------------------------------------------------------------

    @Override
    public boolean isActive(ActivityItem item) {
        if (item.viewId != null) {
            return views.shows(item.viewId);
        }
        TopComponent tc = item.windowId == null ? null : Windows.opened(item.windowId);
        Mode panel = WindowManager.getDefault().findMode(mode.getName() + ProjectWindows.PANEL);
        return tc != null && tc.isShowing() && panel != null && WindowManager.getDefault().findMode(tc) == panel;
    }

    @Override
    public void activate(ActivityItem item, Object source) {
        if (item.viewId != null) {
            if (views.shows(item.viewId)) {
                views.hide(item.viewId);
                shownChanged();
            } else {
                show(item.viewId);
            }
            return;
        }
        if (item.windowId != null) {
            TopComponent tc = Windows.opened(item.windowId);
            if (tc != null && isActive(item)) {
                ProjectWindows.sendHome(tc); // second click: back where it lives in the main window
                return;
            }
            if (tc == null) {
                tc = Windows.finder.apply(item.windowId);
            }
            if (tc != null) {
                ProjectWindows.bringInto(tc, ProjectWindows.panelFor(mode)); // into this window's panel
                attachPanel();
                return;
            }
        }
        ActivityBar.runAction(item, source);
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

    /** With no file open the empty editor takes the nodes, so menus and shortcuts work on them; a file keeps its own. */
    @Override
    public void select(org.openide.nodes.Node[] nodes) {
        TopComponent tc = mode.getSelectedTopComponent();
        if (tc instanceof EmptyEditor) {
            tc.setActivatedNodes(nodes);
        }
    }
}
