package io.github.chris2011.netbeans.plugins.vscodelook.activitybar;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Windows;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.contrib.Contributions;
import io.github.chris2011.netbeans.plugins.vscodelook.plugins.PluginsView;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.scm.ScmView;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBarWindows;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.event.ActionEvent;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.logging.Logger;
import javax.swing.Action;
import javax.swing.BoxLayout;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeListener;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/**
 * Vertical bar at the left edge of the main window, like the activity bar of VS Code (SPEC.md 2.2).
 * A click toggles: side bar views (Explorer, Search, Source Control, Services) and NetBeans windows go on and off.
 * Items can be reordered by dragging, and hidden in the context menu; both are saved.
 */
public final class ActivityBar extends JPanel {

    public static final Logger LOG = Logger.getLogger(ActivityBar.class.getName());
    /** Width of the bar and size of one item (not WIDTH: JComponent inherits ImageObserver.WIDTH = 1). */
    public static final int BAR_SIZE = 48;

    /** The same as it is now: in the compact mode, with the zoom. */
    public static int itemSize() {
        return io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom.scale(baseSize());
    }

    static int baseSize() {
        return io.github.chris2011.netbeans.plugins.vscodelook.viewmode.CompactMode.isOn() ? 38 : BAR_SIZE;
    }

    /** The compact mode was switched: new icons in every bar. */
    public static void sizeChanged() {
        itemsChanged();
        List<ActivityBar> bars = new ArrayList<>(OTHERS);
        if (installed != null) {
            bars.add(installed);
        }
        for (ActivityBar bar : bars) {
            bar.bottom.removeAll();
            bar.fill(bar.bottom, BOTTOM);
            bar.revalidate();
        }
    }

    public static final List<ActivityItem> TOP = List.of(
            new ActivityItem("Explorer", "projects", "explorer", null, null,
                    () -> unsaved(ProjectScope.MAIN)),
            new ActivityItem("Search", "search", "search", null, null, null),
            new ActivityItem("Source Control", "git", "scm", null, null, ScmView::changeCount),
            new ActivityItem("Services", "services", "services", null, null, null),
            new ActivityItem("Debugging", "debug", null, "debuggingView",
                    "Actions/Window/Debug/org-netbeans-modules-debugger-ui-actions-DebuggingViewAction.instance", null, true),
            new ActivityItem("Test Results", "testing", null, "gsf-testrunner-results", null, null, true),
            new ActivityItem("Navigator", "navigator", "navigator", null, null, null),
            new ActivityItem("Plugins", "plugins", "plugins", null, null, PluginsView::updateCount));

    public static final List<ActivityItem> BOTTOM = List.of(
            new ActivityItem("Options", "settings", null, null,
                    "Actions/Window/io-github-chris2011-netbeans-plugins-vscodelook-OpenOptions.instance", null));

    public static volatile List<ActivityItem> items;

    /** Built-in items plus those other plugins contribute in the layer (Contributions), read once. */
    public static List<ActivityItem> items() {
        List<ActivityItem> all = items;
        if (all == null) {
            List<ActivityItem> list = new ArrayList<>(TOP);
            list.addAll(Contributions.activityItems(FileUtil.getConfigRoot(), SideBar::register));
            list.addAll(io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.CustomViews.items());
            all = items = List.copyOf(list);
        }
        return all;
    }

    /** Views were added or removed (a section dragged onto the bar): every bar shows the new set of icons. */
    public static void itemsChanged() {
        items = null;
        SwingUtilities.invokeLater(() -> {
            java.util.List<ActivityBar> bars = new ArrayList<>(OTHERS);
            if (installed != null) {
                bars.add(installed);
            }
            for (ActivityBar bar : bars) {
                bar.refill();
            }
        });
    }

    /** Finds (and if needed creates) a window by id. Replaced by tests: the unit-test window system has no registry by id. */

    public static ActivityBar installed;

    /** Adds the bar to the main window. Call on the EDT once the UI is ready. */
    public static void install() {
        if (!tryInstall()) {
            LOG.warning("Main window has no free BorderLayout.WEST slot; activity bar not installed");
        }
    }

    /** Adds the bar to the main window if it is built far enough (before it is shown, at startup); true when there. */
    public static boolean tryInstall() {
        Frame frame = WindowManager.getDefault().getMainWindow();
        Container content = frame instanceof JFrame ? ((JFrame) frame).getContentPane() : null;
        if (installed != null && installed.getParent() == content) {
            return true;
        }
        if (installed != null && installed.getParent() != null) { // NetBeans replaced the content pane while starting
            installed.getParent().remove(installed);
        }
        if (content == null || !(content.getLayout() instanceof BorderLayout)
                || ((BorderLayout) content.getLayout()).getLayoutComponent(BorderLayout.WEST) != null) {
            return false;
        }
        if (installed == null) {
            installed = new ActivityBar();
        }
        content.add(installed, BorderLayout.WEST);
        content.revalidate();
        return true;
    }

    /** Removes the bar again. Call on the EDT. */
    public static void uninstall() {
        if (installed == null) {
            return;
        }
        installed.removeListeners();
        Container parent = installed.getParent();
        if (parent != null) {
            parent.remove(installed);
            parent.revalidate();
            parent.repaint();
        }
        installed = null;
    }

    public static ActivityBar installed() {
        return installed;
    }

    /** Bars of other windows (project windows), repainted with the main one. */
    private static final java.util.Set<ActivityBar> OTHERS = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    private static final java.util.concurrent.atomic.AtomicBoolean REFRESHING = new java.util.concurrent.atomic.AtomicBoolean();

    /** Repaints active markers and badges, from any thread. */
    public static void refresh() {
        if (!REFRESHING.compareAndSet(false, true)) {
            return; // on its way
        }
        SwingUtilities.invokeLater(() -> {
            REFRESHING.set(false);
            if (installed != null) {
                installed.repaint();
            }
            OTHERS.forEach(ActivityBar::repaint);
        });
    }

    /** Option: the bar is shown. */
    public static final String SHOWN = "activityBar.shown";
    private final java.util.prefs.PreferenceChangeListener shownOption = e -> {
        if (SHOWN.equals(e.getKey())) {
            SwingUtilities.invokeLater(() -> setVisible(Settings.prefs().getBoolean(SHOWN, true)));
        } else if (Settings.HIDDEN_ITEMS.equals(e.getKey())) {
            SwingUtilities.invokeLater(this::refill);
        }
    };

    private final PropertyChangeListener windowListener = e -> refresh();
    private final ChangeListener modifiedListener = e -> refresh();
    /**
     * The bar is a Matisse form ({@code ActivityBar.form}): a column at the top for the views, one at the bottom
     * (Options). The icons in them are {@link ActivityTab}s added here, in the saved order.
     */
    /** The window this bar belongs to besides the main window, or null (the main window's bar). */
    public final ActivityHost host;

    public ActivityBar() {
        this(null);
    }

    /** A bar for another window: its clicks go to {@code host} (stop listening with {@link #dispose()}). */
    public ActivityBar(ActivityHost host) {
        this.host = host;
        if (host != null) {
            OTHERS.add(this);
        }
        initComponents();
        setOpaque(true);
        enableEvents(java.awt.AWTEvent.MOUSE_EVENT_MASK); // else a right click beside the icons goes to the window
        top.setInheritsPopupMenu(true);
        bottom.setInheritsPopupMenu(true);
        refill();
        fill(bottom, BOTTOM);
        TopComponent.getRegistry().addPropertyChangeListener(windowListener);
        DataObject.getRegistry().addChangeListener(modifiedListener);
        Settings.prefs().addPreferenceChangeListener(shownOption);
        setVisible(Settings.prefs().getBoolean(SHOWN, true));
    }

    /** A bar of another window is no longer needed. */
    public void dispose() {
        removeListeners();
        OTHERS.remove(this);
    }

    private void removeListeners() {
        TopComponent.getRegistry().removePropertyChangeListener(windowListener);
        DataObject.getRegistry().removeChangeListener(modifiedListener);
        try {
            Settings.prefs().removePreferenceChangeListener(shownOption);
        } catch (IllegalArgumentException ex) {
            // was not listening
        }
    }

    /** Items in the saved order; items the saved order does not know (new in an update) go to the end. */
    public static List<ActivityItem> ordered(List<ActivityItem> items, List<String> order) {
        List<ActivityItem> sorted = new ArrayList<>(items);
        sorted.sort(Comparator.comparingInt(i -> {
            int at = order.contains(i.key()) ? order.indexOf(i.key()) : order.indexOf(i.icon); // icons: saved by older versions
            return at < 0 ? Integer.MAX_VALUE : at;
        }));
        return sorted;
    }

    /** The items at the top as the options say now. */
    private void refill() {
        List<String> hidden = Settings.hiddenItems();
        List<ActivityItem> shown = ordered(items(), Settings.itemOrder());
        shown.removeIf(i -> hidden.contains(i.key()));
        top.removeAll();
        fill(top, shown);
        top.revalidate();
        top.repaint();
    }

    /** Right click anywhere on the bar: a tick for each item it shows, in every window. The options at the bottom stay. */
    @Override
    public JPopupMenu getComponentPopupMenu() {
        JPopupMenu menu = new JPopupMenu() {
            @Override
            public void show(Component over, int x, int y) { // of the bar: Java closes it when the icon under it goes away
                java.awt.Point at = SwingUtilities.convertPoint(over, x, y, ActivityBar.this);
                super.show(ActivityBar.this, at.x, at.y);
            }
        };
        List<String> hidden = Settings.hiddenItems();
        for (ActivityItem item : ordered(items(), Settings.itemOrder())) {
            if (host != null && !host.offers(item)) {
                continue;
            }
            JCheckBoxMenuItem tick = new JCheckBoxMenuItem(item.name, !hidden.contains(item.key()));
            tick.putClientProperty("CheckBoxMenuItem.doNotCloseOnMouseClick", true); // several in one go
            tick.addActionListener(e -> {
                if (!tick.isSelected() && isActive(item, top)) {
                    activate(item, top); // closes it: nothing would show what is open
                }
                Settings.setHidden(item.key(), !tick.isSelected());
            });
            menu.add(tick);
        }
        return menu;
    }

    private void fill(JPanel column, List<ActivityItem> items) {
        for (ActivityItem item : items) {
            if (host == null || host.offers(item)) {
                column.add(new ActivityTab(item));
            }
        }
    }

    /**
     * Order of all top items (their keys) after a drag in this bar: as shown, items this bar does not offer where they
     * were.
     */
    public List<String> topOrder() {
        List<String> shown = new ArrayList<>();
        for (Component c : top.getComponents()) {
            shown.add(((ActivityTab) c).item.key());
        }
        List<String> order = new ArrayList<>(shown);
        List<ActivityItem> all = ordered(items(), Settings.itemOrder());
        for (int i = 0; i < all.size(); i++) {
            if (!shown.contains(all.get(i).key())) {
                order.add(Math.min(i, order.size()), all.get(i).key());
            }
        }
        return order;
    }

    /** Puts an item before the icon that is at {@code slot} now (their number: behind the last one), in every window. */
    public void place(String key, int slot) {
        int n = top.getComponentCount();
        String next = slot < n ? ((ActivityTab) top.getComponent(slot)).item.key() : null;
        if (!key.equals(next)) {
            List<String> order = topOrder();
            order.remove(key);
            order.add(next == null ? order.size() : order.indexOf(next), key);
            Settings.setItemOrder(order);
        }
        itemsChanged();
    }

    /** Names of the top items as shown (E2E). */
    public List<String> topNames() {
        List<String> names = new ArrayList<>();
        for (Component c : top.getComponents()) {
            names.add(((ActivityTab) c).item.name);
        }
        return names;
    }

    /** Drag &amp; drop: moves {@code tab} to the slot under {@code y} (in top-column coordinates). */
    void moveTo(ActivityTab tab, int y) {
        int index = Math.max(0, Math.min(top.getComponentCount() - 1, y / itemSize()));
        if (top.getComponentZOrder(tab) != index) {
            top.remove(tab);
            top.add(tab, index);
            top.revalidate();
            top.repaint();
        }
    }

    @Override
    protected void paintComponent(Graphics g) {
        java.awt.Color own = io.github.chris2011.netbeans.plugins.vscodelook.theme.WorkspaceColors.of(this);
        g.setColor(own != null ? own : Colors.color("ActivityBar.background", "#181818", "#FAFAFD"));
        g.fillRect(0, 0, getWidth(), getHeight());
        // no border line: the side bar and the editor are cards with their own edge (RoundedPanes)
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(itemSize(), super.getPreferredSize().height);
    }

    /** Active marker of a tab: asks the window the tab's bar belongs to. */
    static boolean isActive(ActivityItem item, java.awt.Component tab) {
        ActivityHost host = hostOf(tab);
        return host != null ? host.isActive(item) : isActive(item);
    }

    /** The number on an icon, for the window its bar belongs to. */
    static int badge(ActivityItem item, Component tab) {
        ActivityHost host = hostOf(tab);
        return host != null ? host.badge(item) : item.badge == null ? 0 : item.badge.getAsInt();
    }

    /** Unsaved files of a window's projects. */
    public static int unsaved(ProjectScope scope) {
        int n = 0;
        for (DataObject d : DataObject.getRegistry().getModified()) {
            java.io.File f = FileUtil.toFile(d.getPrimaryFile());
            n += f == null ? scope == ProjectScope.MAIN ? 1 : 0 : scope.contains(f) ? 1 : 0;
        }
        return n;
    }

    private static ActivityHost hostOf(Object source) {
        if (source instanceof ActivityHost) { // e.g. the palette of a project window
            return (ActivityHost) source;
        }
        ActivityBar bar = source instanceof Component
                ? (ActivityBar) SwingUtilities.getAncestorOfClass(ActivityBar.class, (Component) source) : null;
        return bar == null ? null : bar.host;
    }

    public static boolean isActive(ActivityItem item) {
        if (item.viewId != null) {
            return SideBar.isShowing(item.viewId);
        }
        TopComponent tc = Windows.opened(item.windowId);
        return tc != null && tc.isShowing();
    }

    /** Click: toggle the view or window on/off, or run the action. */
    public static void activate(ActivityItem item, Object source) {
        ActivityHost host = hostOf(source);
        if (host != null) {
            host.activate(item, source);
            return;
        }
        if (item.viewId != null) {
            SideBar.toggle(item.viewId);
            return;
        }
        TopComponent tc = Windows.opened(item.windowId);
        if (tc != null && tc.isShowing()) {
            tc.close();
            return;
        }
        if (item.windowId != null) {
            if (tc == null) {
                tc = Windows.finder.apply(item.windowId);
            }
            if (tc != null) {
                if (item.sideBar) {
                    SideBarWindows.show(tc, item.windowId);
                } else {
                    tc.open();
                    tc.requestActive();
                }
                return;
            }
        }
        runAction(item, source);
    }

    /** An item that is an action (Options): runs it. */
    public static void runAction(ActivityItem item, Object source) {
        Action action = item.actionPath == null ? null : FileUtil.getConfigObject(item.actionPath, Action.class);
        if (action != null) {
            action.actionPerformed(new ActionEvent(source, ActionEvent.ACTION_PERFORMED, ""));
        } else {
            LOG.info("Nothing to open for activity bar item " + item.name);
        }
    }

    /** This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {
        top = new javax.swing.JPanel();
        bottom = new javax.swing.JPanel();

        setLayout(new java.awt.BorderLayout());

        top.setOpaque(false);
        top.setLayout(new javax.swing.BoxLayout(top, 1));
        add(top, java.awt.BorderLayout.NORTH);

        bottom.setOpaque(false);
        bottom.setLayout(new javax.swing.BoxLayout(bottom, 1));
        add(bottom, java.awt.BorderLayout.SOUTH);
    }// </editor-fold>//GEN-END:initComponents

    // Variables declaration - do not modify//GEN-BEGIN:variables
    public javax.swing.JPanel top;
    javax.swing.JPanel bottom;
    // End of variables declaration//GEN-END:variables
}
