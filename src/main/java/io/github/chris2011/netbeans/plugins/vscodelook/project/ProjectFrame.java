package io.github.chris2011.netbeans.plugins.vscodelook.project;

import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityHost;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityItem;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Windows;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.menu.BurgerMenu;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.Palette;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteSearchBox;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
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
import org.netbeans.api.project.Project;
import org.openide.filesystems.FileUtil;
import org.openide.windows.Mode;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/**
 * The frame of a project window (SPEC.md 3) as a VS Code window: menu bar with the burger menu (NetBeans' menus) and
 * the search box (command palette over this window), activity bar and side bar on the left, the editors in the
 * middle, a status bar at the bottom. The side bar's Explorer shows this project; the other views are the main
 * window's (they move here while shown). NetBeans windows of the bottom panel and of the activity bar (Output,
 * Notifications, Debugging, ...) go to the panel window docked below this one: a second separated mode, as NetBeans
 * draws one tab area per floating window. The frame is NetBeans' own window of the separated mode; this adds to its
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

    final Mode mode;
    final File dir;
    final Window window;
    final ActivityBar bar;
    private final JPanel west = new JPanel(new BorderLayout());
    private final JPanel side = new JPanel(new BorderLayout());
    private final JLabel title = new JLabel();
    /** Right edge of the side bar: drag to change its width. */
    private final JComponent sash = new JComponent() {
    };
    private String shownView;
    private JComponent explorer;
    private int sideWidth = 280;

    private ProjectFrame(Mode mode, File dir, Window window) {
        this.mode = mode;
        this.dir = dir;
        this.window = window;
        this.bar = new ActivityBar(this);
        this.status = new StatusBar(this);
    }

    /** The project window of an editor mode, or null. */
    static ProjectFrame ofMode(Mode mode) {
        for (ProjectFrame f : FRAMES.values()) {
            if (f.mode == mode) {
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

    /** The project window {@code window} is (or whose panel window it is), or null. */
    static ProjectFrame of(Window window) {
        if (window == null) {
            return null;
        }
        ProjectFrame f = FRAMES.get(window);
        if (f == null) {
            for (ProjectFrame each : FRAMES.values()) {
                if (each.panelWindow == window) {
                    return each;
                }
            }
        }
        return f;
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
        ProjectFrame frame = new ProjectFrame(mode, dir, w);
        if (frame.install()) {
            FRAMES.put(w, frame);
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
        menus.add(new PaletteSearchBox());
        rpc.getRootPane().setJMenuBar(menus);
        rpc.getRootPane().putClientProperty(Palette.OWN_WINDOW, Boolean.TRUE);

        title.setBorder(BorderFactory.createEmptyBorder(8, 12, 6, 8));
        side.add(title, BorderLayout.NORTH);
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
        west.setBackground(Colors.color("SideBar.background", "#181818", "#F8F8F8"));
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
        if (((BorderLayout) content.getLayout()).getLayoutComponent(BorderLayout.SOUTH) == null) {
            content.add(status, BorderLayout.SOUTH);
        }
        content.revalidate();
        window.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                closing = true;
                SwingUtilities.invokeLater(() -> ProjectWindows.windowClosed(mode));
            }

            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
                dispose();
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
        showView("explorer"); // like VS Code: a new window starts with the explorer
        return true;
    }

    /** Frame parts away (window closed or module uninstalled); borrowed views go back to the main side bar. */
    void dispose() {
        FRAMES.remove(window);
        bar.dispose();
        status.dispose();
        if (shownView != null && !"explorer".equals(shownView)) {
            SideBar.reclaim();
        }
        shownView = null;
    }

    // ---- side bar of this window -------------------------------------------------------------------

    String shownView() {
        return side.isVisible() ? shownView : null;
    }

    void showView(String view) {
        JComponent c = "explorer".equals(view) ? explorer() : SideBar.viewFor(view);
        if (c == null) {
            return;
        }
        String before = shownView;
        side.removeAll();
        side.add(title, BorderLayout.NORTH);
        side.add(c, BorderLayout.CENTER);
        side.add(sash, BorderLayout.EAST);
        title.setText(("explorer".equals(view) ? "Explorer" : SideBar.TITLES.getOrDefault(view, view)).toUpperCase());
        shownView = view;
        side.setVisible(true);
        if (before != null && !before.equals(view) && !"explorer".equals(before)) {
            SideBar.reclaim(); // the view shown before goes back to the main window
        }
        west.revalidate();
        west.repaint();
        ActivityBar.refresh();
    }

    void hideView() {
        String before = shownView;
        side.setVisible(false);
        shownView = null;
        if (before != null && !"explorer".equals(before)) {
            SideBar.reclaim();
        }
        west.revalidate();
        ActivityBar.refresh();
    }

    /** This project's tree (like the explorer of a VS Code window with one folder). */
    private JComponent explorer() {
        if (explorer == null) {
            Project project;
            try {
                project = OpenProjectAction.findProject(dir);
            } catch (java.io.IOException ex) {
                project = null;
            }
            if (project == null) {
                return null;
            }
            explorer = new NodeTree(ProjectTreeWindow.root(project));
        }
        return explorer;
    }

    // ---- ActivityHost --------------------------------------------------------------------------------

    @Override
    public boolean isActive(ActivityItem item) {
        if (item.viewId != null) {
            return item.viewId.equals(shownView());
        }
        TopComponent tc = item.windowId == null ? null : Windows.opened(item.windowId);
        Mode panel = WindowManager.getDefault().findMode(mode.getName() + ProjectWindows.PANEL);
        return tc != null && tc.isShowing() && panel != null && WindowManager.getDefault().findMode(tc) == panel;
    }

    @Override
    public void activate(ActivityItem item, Object source) {
        if (item.viewId != null) {
            if (item.viewId.equals(shownView())) {
                hideView();
            } else {
                showView(item.viewId);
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
}
