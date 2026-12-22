package io.github.chris2011.netbeans.plugins.vscodelook.sidebar;

import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.Section;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Windows;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar;
import io.github.chris2011.netbeans.plugins.vscodelook.plugins.PluginsView;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows;
import io.github.chris2011.netbeans.plugins.vscodelook.search.SearchView;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.Sections;

import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.function.Supplier;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import org.netbeans.api.settings.ConvertAsProperties;
import org.openide.nodes.Node;
import org.openide.windows.TopComponent;

/**
 * The VS Code side bar: one TopComponent in its own mode at the left that shows one view (Explorer, Search,
 * Source Control, Services) or, with the "several views" option, a stack of them (SPEC.md 2.1).
 * It cannot be minimized, undocked or maximized: closing it is the "toggle off".
 */
@ConvertAsProperties(dtd = "-//io.github.chris2011.netbeans.plugins.vscodelook//SideBar//EN", autostore = false)
@TopComponent.Description(preferredID = SideBar.ID, persistenceType = TopComponent.PERSISTENCE_ONLY_OPENED)
@TopComponent.Registration(mode = "vscodeSideBar", openAtStartup = false)
public final class SideBar extends TopComponent {

    public static final String ID = "vscodelook-sidebar";

    /** View id to factory, in the order the stack shows them. Replaced by tests. */
    public static final Map<String, Supplier<JComponent>> VIEWS = new LinkedHashMap<>();
    public static final Map<String, String> TITLES = new LinkedHashMap<>();

    static {
        register("explorer", "Explorer", () -> null); // only movable sections (SectionLayout)
        register("search", "Search", SearchView::new);
        register("scm", "Source Control", () -> null); // only movable sections
        register("services", "Services", () -> null);
        register("navigator", "Navigator", () -> null);
        register("plugins", "Plugins", PluginsView::instance); // search on top, lists as sections
        register(io.github.chris2011.netbeans.plugins.vscodelook.debug.DebugView.ID,
                io.github.chris2011.netbeans.plugins.vscodelook.debug.DebugView.TITLE, () -> null); // only sections
        io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.CustomViews.registerAll(); // dragged onto the bar
    }

    public static void register(String id, String title, Supplier<JComponent> factory) {
        VIEWS.put(id, factory);
        TITLES.put(id, title);
    }

    private final ViewStack views = new ViewStack(ProjectScope.MAIN);

    public SideBar() {
        super();
        setLayout(new BorderLayout());
        add(views, BorderLayout.CENTER);
        putClientProperty(PROP_SLIDING_DISABLED, Boolean.TRUE);
        putClientProperty(PROP_UNDOCKING_DISABLED, Boolean.TRUE);
        putClientProperty(PROP_MAXIMIZATION_DISABLED, Boolean.TRUE);
        putClientProperty(PROP_DRAGGING_DISABLED, Boolean.TRUE);
        setName("Explorer");
    }

    /** The single instance, created by the window system on first use. */
    public static SideBar get() {
        TopComponent tc = Windows.finder.apply(ID);
        return tc instanceof SideBar ? (SideBar) tc : null;
    }

    /** True when the side bar is open and shows this view. */
    public static boolean isShowing(String view) {
        SideBar bar = get();
        return bar != null && bar.isOpened() && bar.views.shows(view);
    }

    /** Activity bar click: hide the view if it is shown, else show it (replacing the others unless several are allowed). */
    public static void toggle(String view) {
        SideBar bar = get();
        if (bar == null) {
            return;
        }
        if (bar.isOpened() && bar.views.shows(view)) {
            bar.hideView(view);
        } else {
            bar.showView(view, true);
        }
    }

    /** Shows a view without toggling (hover); {@code focus} false keeps the keyboard where it is. */
    public static void show(String view, boolean focus) {
        // in the EDT: views come into the window (NetBeans' scope list of the Search view waits for the EDT then)
        org.openide.util.Mutex.EVENT.readAccess(() -> {
            SideBar bar = get();
            if (bar != null && !(bar.isOpened() && bar.views.shows(view))) {
                bar.showView(view, focus);
            }
        });
    }

    /** Shows the Search view with {@code text} searched (palette '%'). */
    public static void searchFor(String text) {
        org.openide.util.Mutex.EVENT.readAccess(() -> {
            show("search", true);
            SideBar bar = get();
            if (bar != null) {
                bar.views.searchFor(text);
            }
        });
    }

    /** Shows the Search view limited to {@code include} ("Find..." in a tree's menu). */
    public static void searchIn(String include) {
        org.openide.util.Mutex.EVENT.readAccess(() -> {
            show("search", true);
            SideBar bar = get();
            if (bar != null) {
                bar.views.searchIn(include);
            }
        });
    }

    /** The node selection of the focused tree in the side bar, for context actions. */
    static void activate(Node[] nodes) {
        SideBar bar = get();
        if (bar != null) {
            bar.setActivatedNodes(nodes);
        }
    }

    public List<String> shownViews() {
        return List.copyOf(views.shown);
    }

    void showView(String view, boolean focus) {
        if (!VIEWS.containsKey(view)) {
            return;
        }
        if (!Settings.multipleViews()) {
            SideBarWindows.closeOthers(this); // Debugging and other windows share the column: one area at a time
        }
        views.show(view);
        setName(views.title());
        // modules added to an existing layout can have their window reference read before their mode:
        // dock explicitly, else the window system falls back to the editor area
        org.openide.windows.Mode column = org.openide.windows.WindowManager.getDefault().findMode(SideBarWindows.MODE);
        if (column != null && org.openide.windows.WindowManager.getDefault().findMode(this) != column) {
            column.dockInto(this);
        }
        if (!isOpened()) {
            open();
        }
        if (focus) {
            requestActive();
        } else {
            requestVisible();
        }
        ActivityBar.refresh();
    }

    void hideView(String view) {
        views.hide(view);
        shownChanged();
        ActivityBar.refresh();
    }

    private void shownChanged() {
        if (views.isEmpty()) {
            close();
        } else {
            setName(views.title());
        }
    }

    /** The main window's view with its sections (E2E). */
    public static JComponent viewFor(String id) {
        SideBar bar = get();
        return bar == null ? null : bar.views.view(id);
    }

    /** What the side bar shows now (E2E). */
    public java.awt.Container shownStack() {
        return (java.awt.Container) views.getComponent(0);
    }

    /** Sections were dragged: every window shows its views with the new sections. */
    public static void sectionsMoved() {
        SideBar bar = get();
        if (bar != null) {
            bar.views.sectionsMoved();
            if (bar.isOpened()) {
                bar.shownChanged();
            }
        }
        ProjectWindows.sectionsMoved();
    }

    /** The section keys a view shows now (tests, E2E). */
    public List<String> sectionKeys(String id) {
        Sections s = (Sections) views.view(id);
        List<String> keys = new ArrayList<>();
        for (java.awt.Component c : s.getComponents()) {
            keys.add(((Section) c).key);
        }
        return keys;
    }

    @Override
    protected String preferredID() {
        return ID;
    }

    @Override
    protected void componentClosed() {
        views.shown.clear();
        ActivityBar.refresh();
    }

    @Override
    protected void componentOpened() {
        if (views.isEmpty()) {
            showView("explorer", false); // restored by the window system without a view
        }
        SwingUtilities.invokeLater(this::noMinimizedState);
    }

    /**
     * NetBeans' "minimize window group" button (the minus of the tab row) would leave a slim strip at the edge. The
     * button can only be hidden globally, so minimizing closes the side bar instead, like the X and the activity bar.
     */
    @Override
    protected void componentHidden() {
        super.componentHidden();
        SwingUtilities.invokeLater(this::noMinimizedState);
    }

    void noMinimizedState() {
        org.openide.windows.WindowManager wm = org.openide.windows.WindowManager.getDefault();
        if (isOpened() && wm.isTopComponentMinimized(this)) {
            wm.setTopComponentMinimized(this, false);
            close();
        }
    }

    void writeProperties(Properties p) {
        p.setProperty("version", "1.0");
        p.setProperty("views", String.join(",", views.shown));
    }

    void readProperties(Properties p) {
        for (String id : p.getProperty("views", "").split(",")) {
            if (VIEWS.containsKey(id)) {
                views.shown.add(id);
            }
        }
        if (!views.isEmpty()) {
            views.rebuild();
            setName(views.title());
        }
    }
}
