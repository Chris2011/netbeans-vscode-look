package io.github.chris2011.netbeans.plugins.vscodelook.sidebar;

import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.Section;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Windows;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar;
import io.github.chris2011.netbeans.plugins.vscodelook.plugins.PluginsView;
import io.github.chris2011.netbeans.plugins.vscodelook.scm.ScmView;
import io.github.chris2011.netbeans.plugins.vscodelook.search.SearchView;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.SectionLayout;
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
        register("plugins", "Plugins", PluginsView::instance); // search on top, lists as sections
        io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.CustomViews.registerAll(); // dragged onto the bar
    }

    public static void register(String id, String title, Supplier<JComponent> factory) {
        VIEWS.put(id, factory);
        TITLES.put(id, title);
    }

    /** A view's own content (Search, Source Control, ...), made once. */
    private final Map<String, JComponent> owns = new LinkedHashMap<>();
    /** A view with its movable sections; rebuilt when sections move. */
    private final Map<String, JComponent> created = new LinkedHashMap<>();
    private final List<String> shown = new ArrayList<>();

    public SideBar() {
        super();
        setLayout(new BorderLayout());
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
        return bar != null && bar.isOpened() && bar.shown.contains(view);
    }

    /** Activity bar click: hide the view if it is shown, else show it (replacing the others unless several are allowed). */
    public static void toggle(String view) {
        SideBar bar = get();
        if (bar == null) {
            return;
        }
        if (bar.isOpened() && bar.shown.contains(view)) {
            bar.hideView(view);
        } else {
            bar.showView(view, true);
        }
    }

    /** Shows a view without toggling (hover); {@code focus} false keeps the keyboard where it is. */
    public static void show(String view, boolean focus) {
        SideBar bar = get();
        if (bar != null && !(bar.isOpened() && bar.shown.contains(view))) {
            bar.showView(view, focus);
        }
    }

    /** Shows the Search view with {@code text} searched (palette '%'). */
    public static void searchFor(String text) {
        show("search", true);
        SideBar bar = get();
        if (bar != null && bar.owns.get("search") instanceof SearchView) {
            SearchView view = (SearchView) bar.owns.get("search");
            view.query.setText(text);
            view.search();
        }
    }

    /** The node selection of the focused tree in the side bar, for context actions. */
    static void activate(Node[] nodes) {
        SideBar bar = get();
        if (bar != null) {
            bar.setActivatedNodes(nodes);
        }
    }

    public List<String> shownViews() {
        return List.copyOf(shown);
    }

    void showView(String view, boolean focus) {
        if (!VIEWS.containsKey(view)) {
            return;
        }
        if (!Settings.multipleViews()) {
            shown.clear();
            SideBarWindows.closeOthers(this); // Debugging/Navigator share the column: one area at a time
        }
        shown.remove(view);
        shown.add(view);
        rebuild();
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
        shown.remove(view);
        if (shown.isEmpty()) {
            close();
        } else {
            rebuild();
        }
        ActivityBar.refresh();
    }

    private void rebuild() {
        shown.removeIf(id -> !VIEWS.containsKey(id)); // a view of its own that lost its last section is gone
        if (shown.isEmpty()) {
            removeAll();
            close();
            return;
        }
        removeAll();
        if (shown.size() == 1) {
            String id = shown.get(0);
            add(view(id), BorderLayout.CENTER);
            setName(TITLES.get(id));
        } else {
            Sections stack = new Sections(false);
            for (String id : VIEWS.keySet()) { // stable order, like VS Code's view containers
                if (shown.contains(id)) {
                    stack.add(id, TITLES.get(id), view(id), true);
                }
            }
            add(stack, BorderLayout.CENTER);
            setName(String.join(" · ", shown.stream().map(TITLES::get).toArray(String[]::new)));
        }
        revalidate();
        repaint();
    }

    /**
     * A view (its sections) for another window's side bar (a project window): the same components as here, so they
     * move there; {@link #reclaim()} brings them back.
     */
    public static JComponent viewFor(String id) {
        SideBar bar = get();
        return bar == null ? null : bar.view(id);
    }

    /** Takes back the views another window borrowed, if this side bar shows them. */
    public static void reclaim() {
        SideBar bar = get();
        if (bar != null && bar.isOpened() && !bar.shown.isEmpty()) {
            bar.rebuild();
        }
    }

    JComponent view(String id) {
        JComponent view = created.get(id);
        if (view == null) {
            JComponent own = owns.get(id);
            if (own == null) {
                own = VIEWS.get(id).get();
                if (own != null) {
                    owns.put(id, own);
                }
            }
            view = SectionLayout.compose(id, TITLES.get(id), own);
            created.put(id, view);
        }
        return view;
    }

    /** Sections were dragged: show every view with its new sections. */
    public static void sectionsMoved() {
        SideBar bar = get();
        if (bar != null) {
            bar.created.clear();
            if (bar.isOpened() && !bar.shown.isEmpty()) {
                bar.rebuild();
            }
        }
    }

    /** The section keys a view shows now (tests, E2E). */
    public List<String> sectionKeys(String id) {
        Sections s = (Sections) view(id);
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
        shown.clear();
        ActivityBar.refresh();
    }

    @Override
    protected void componentOpened() {
        if (shown.isEmpty()) {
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
        p.setProperty("views", String.join(",", shown));
    }

    void readProperties(Properties p) {
        for (String id : p.getProperty("views", "").split(",")) {
            if (VIEWS.containsKey(id)) {
                shown.add(id);
            }
        }
        if (!shown.isEmpty()) {
            rebuild();
        }
    }
}
