package io.github.chris2011.netbeans.plugins.vscodelook.common;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.awt.AWTEvent;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GradientPaint;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.AWTEventListener;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.prefs.PreferenceChangeListener;
import javax.swing.CellRendererPane;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JTree;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.event.ChangeListener;
import javax.swing.event.TreeExpansionEvent;
import javax.swing.event.TreeExpansionListener;
import javax.swing.event.TreeModelEvent;
import javax.swing.event.TreeModelListener;
import javax.swing.plaf.basic.BasicTreeUI;
import javax.swing.tree.TreeModel;
import javax.swing.tree.TreePath;

/**
 * Sticky scroll of trees, like VS Code's (SPEC.md 2z): while a tree scrolls, the parents of its first row stay at the
 * top, the parent first, then its child and so on; a parent whose last child scrolls away is pushed out by the next
 * node. A click on one shows it in the tree. For every tree in a scroll pane, NetBeans' own too: a tree gets it when it
 * is shown. Option "Sticky Scroll in Trees". Whatever the option: a branch opens where it is, only the user scrolls.
 */
public final class StickyScroll extends JComponent {

    public static final String KEY = "tree.stickyScroll";
    /** VS Code shows at most seven. */
    static final int MAX = 7;
    private static final String INSTALLED = "vscodelook.stickyScroll";
    private static final Map<StickyScroll, Boolean> ALL = Collections.synchronizedMap(new WeakHashMap<>());

    private static final AWTEventListener SHOWN = e -> {
        if (e instanceof HierarchyEvent && (((HierarchyEvent) e).getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0
                && e.getSource() instanceof JTree && ((JTree) e.getSource()).isShowing()) {
            JTree tree = (JTree) e.getSource();
            SwingUtilities.invokeLater(() -> attach(tree)); // not while the hierarchy is being changed
        }
    };
    private static final PreferenceChangeListener OPTION = e -> {
        if (KEY.equals(e.getKey())) {
            SwingUtilities.invokeLater(StickyScroll::updateAll);
        }
    };
    private static boolean installed;

    private final JTree tree;
    private final JViewport viewport;
    private final int scrollMode;
    private final boolean scrollsOnExpand;
    private final CellRendererPane renderers = new CellRendererPane();
    /** Shown parents, the outermost first, with their top (in this component) and height. */
    private final List<TreePath> paths = new ArrayList<>();
    private int[] tops = new int[0];
    private int[] heights = new int[0];
    /** Height of the rows; the shadow is below it. */
    private int rows;

    private final ChangeListener scrolled = e -> update();
    private final TreeExpansionListener expanded = new TreeExpansionListener() {
        @Override
        public void treeExpanded(TreeExpansionEvent event) {
            later();
        }

        @Override
        public void treeCollapsed(TreeExpansionEvent event) {
            later();
        }
    };
    private final TreeModelListener changed = new TreeModelListener() {
        @Override
        public void treeNodesChanged(TreeModelEvent e) {
            later();
        }

        @Override
        public void treeNodesInserted(TreeModelEvent e) {
            later();
        }

        @Override
        public void treeNodesRemoved(TreeModelEvent e) {
            later();
        }

        @Override
        public void treeStructureChanged(TreeModelEvent e) {
            later();
        }
    };
    private final PropertyChangeListener model = e -> {
        if (e.getOldValue() instanceof TreeModel) {
            ((TreeModel) e.getOldValue()).removeTreeModelListener(changed);
        }
        if (e.getNewValue() instanceof TreeModel) {
            ((TreeModel) e.getNewValue()).addTreeModelListener(changed);
        }
        later();
    };

    /** NetBeans switches it on again in some of its trees (Gradle tasks, test results). */
    private final PropertyChangeListener scrolls = e -> {
        if (Boolean.TRUE.equals(e.getNewValue())) {
            ((JTree) e.getSource()).setScrollsOnExpand(false);
        }
    };

    private StickyScroll(JTree tree, JViewport viewport) {
        this.tree = tree;
        this.viewport = viewport;
        this.scrollMode = viewport.getScrollMode();
        this.scrollsOnExpand = tree.getScrollsOnExpand();
        setName("stickyScroll");
        add(renderers);
        setVisible(false);
        setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR)); // a click reveals the row
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e)) {
                    reveal(e.getY());
                }
                e.consume();
            }
        });
    }

    public static boolean enabled() {
        return Settings.prefs().getBoolean(KEY, true);
    }

    /** At module start: trees get it when they are shown, those shown already now. */
    public static void install() {
        if (installed) {
            return;
        }
        installed = true;
        Toolkit.getDefaultToolkit().addAWTEventListener(SHOWN, AWTEvent.HIERARCHY_EVENT_MASK);
        Settings.prefs().addPreferenceChangeListener(OPTION);
        SwingUtilities.invokeLater(() -> {
            for (Window w : Window.getWindows()) {
                attachAll(w);
            }
        });
    }

    public static void uninstall() {
        if (!installed) {
            return;
        }
        installed = false;
        Toolkit.getDefaultToolkit().removeAWTEventListener(SHOWN);
        try {
            Settings.prefs().removePreferenceChangeListener(OPTION);
        } catch (IllegalArgumentException e) {
            // was not listening
        }
        Runnable off = () -> {
            for (StickyScroll s : new ArrayList<>(ALL.keySet())) {
                s.detach();
            }
        };
        if (SwingUtilities.isEventDispatchThread()) {
            off.run();
        } else {
            SwingUtilities.invokeLater(off);
        }
    }

    private static void attachAll(Container c) {
        for (Component child : c.getComponents()) {
            if (child instanceof JTree && child.isShowing()) {
                attach((JTree) child);
            } else if (child instanceof Container) {
                attachAll((Container) child);
            }
        }
    }

    /** Once per tree, when it is the view of a scroll pane. */
    static StickyScroll attach(JTree tree) {
        Object done = tree.getClientProperty(INSTALLED);
        if (done instanceof StickyScroll) {
            return (StickyScroll) done;
        }
        if (!(tree.getParent() instanceof JViewport)) {
            return null;
        }
        StickyScroll s = new StickyScroll(tree, (JViewport) tree.getParent());
        tree.putClientProperty(INSTALLED, s);
        tree.add(s);
        tree.setScrollsOnExpand(false); // else the opened node jumps to the top, for all its children to be seen
        s.viewport.addChangeListener(s.scrolled);
        tree.addTreeExpansionListener(s.expanded);
        tree.addPropertyChangeListener(JTree.SCROLLS_ON_EXPAND_PROPERTY, s.scrolls);
        tree.addPropertyChangeListener(JTree.TREE_MODEL_PROPERTY, s.model);
        if (tree.getModel() != null) {
            tree.getModel().addTreeModelListener(s.changed);
        }
        ALL.put(s, Boolean.TRUE);
        s.update();
        return s;
    }

    private void detach() {
        viewport.removeChangeListener(scrolled);
        viewport.setScrollMode(scrollMode);
        tree.removePropertyChangeListener(JTree.SCROLLS_ON_EXPAND_PROPERTY, scrolls);
        tree.setScrollsOnExpand(scrollsOnExpand);
        tree.removeTreeExpansionListener(expanded);
        tree.removePropertyChangeListener(JTree.TREE_MODEL_PROPERTY, model);
        if (tree.getModel() != null) {
            tree.getModel().removeTreeModelListener(changed);
        }
        tree.remove(this);
        tree.putClientProperty(INSTALLED, null);
        tree.repaint();
        ALL.remove(this);
    }

    private static void updateAll() {
        for (StickyScroll s : new ArrayList<>(ALL.keySet())) {
            s.update();
        }
    }

    private void later() {
        SwingUtilities.invokeLater(this::update);
    }

    /** The parents of the first row, pushed up where the next node comes. */
    void update() {
        paths.clear();
        Rectangle view = viewport.getViewRect();
        if (!enabled() || tree.getRowCount() == 0 || view.height <= 0) {
            hideIt();
            return;
        }
        int level = tree.isRootVisible() ? 1 : 2; // path length of the top level
        List<Integer> hs = new ArrayList<>();
        int stack = 0;
        while (paths.size() < MAX) {
            int probe = view.y + stack;
            int row = tree.getClosestRowForLocation(view.x, probe);
            TreePath at = row < 0 ? null : tree.getPathForRow(row);
            int length = level + paths.size();
            if (at == null || at.getPathCount() < length || at.getPathCount() == length
                    && (!tree.isExpanded(at) || tree.getModel().isLeaf(at.getLastPathComponent()))) {
                break; // nothing in it; an open one stays from the first pixel on, not when its whole row is gone
            }
            TreePath parent = at;
            while (parent.getPathCount() > length) {
                parent = parent.getParentPath();
            }
            Rectangle r = tree.getPathBounds(parent);
            if (r == null || r.y >= probe) {
                break; // still in view itself
            }
            paths.add(parent);
            hs.add(r.height);
            stack += r.height;
        }
        if (paths.isEmpty()) {
            hideIt();
            return;
        }
        int n = paths.size();
        tops = new int[n];
        heights = new int[n];
        int y = 0;
        for (int i = 0; i < n; i++) {
            heights[i] = hs.get(i);
            tops[i] = y;
            y += heights[i];
        }
        // the node after its subtree pushes it up; a child slides behind its parent, which stays
        rows = 0;
        for (int i = 0; i < n; i++) {
            int end = subtreeEnd(paths.get(i), view);
            if (end >= 0) {
                tops[i] = Math.min(tops[i], end - view.y - heights[i]);
            }
            rows = Math.max(rows, tops[i] + heights[i]);
        }
        if (rows <= 0) {
            hideIt();
            return;
        }
        viewport.setScrollMode(JViewport.SIMPLE_SCROLL_MODE); // blitting would move the painted rows along
        setBounds(view.x, view.y, view.width, rows + shadow());
        setVisible(true);
        repaint();
    }

    private void hideIt() {
        if (isVisible()) {
            setVisible(false);
            viewport.setScrollMode(scrollMode);
        }
    }

    /** Top of the first row after the subtree of {@code parent}, if it is in view; -1 else. */
    private int subtreeEnd(TreePath parent, Rectangle view) {
        int row = tree.getRowForPath(parent);
        int last = tree.getClosestRowForLocation(view.x, view.y + view.height);
        for (int r = Math.max(0, row); r <= last && r < tree.getRowCount(); r++) {
            TreePath p = tree.getPathForRow(r);
            if (p != null && !parent.isDescendant(p)) {
                Rectangle b = tree.getRowBounds(r);
                return b == null ? -1 : b.y;
            }
        }
        return -1;
    }

    private static int shadow() {
        return 4;
    }

    @Override
    public boolean contains(int x, int y) {
        return x >= 0 && x < getWidth() && y >= 0 && y < rows; // the shadow lets the clicks through
    }

    /** A click on a parent: shown in the tree where it is now, selected. */
    private void reveal(int y) {
        for (int i = 0; i < paths.size(); i++) { // the parents lie on top
            if (y >= tops[i] && y < tops[i] + heights[i]) {
                TreePath p = paths.get(i);
                Rectangle r = tree.getPathBounds(p);
                tree.setSelectionPath(p);
                if (r != null) {
                    viewport.setViewPosition(new Point(viewport.getViewPosition().x, Math.max(0, r.y - Math.max(0, tops[i]))));
                }
                tree.requestFocusInWindow();
                return;
            }
        }
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        Color background = tree.getBackground() != null ? tree.getBackground() : UIManager.getColor("Tree.background");
        g2.setColor(background);
        g2.fillRect(0, 0, getWidth(), rows);
        Rectangle view = viewport.getViewRect();
        Icon open = UIManager.getIcon("Tree.expandedIcon");
        int indent = tree.getUI() instanceof BasicTreeUI ? ((BasicTreeUI) tree.getUI()).getRightChildIndent() : 8;
        for (int i = paths.size() - 1; i >= 0; i--) { // the parents last, on top of a child sliding behind them
            TreePath p = paths.get(i);
            int row = tree.getRowForPath(p);
            Rectangle r = tree.getPathBounds(p);
            if (r == null || tops[i] + heights[i] <= 0) {
                continue;
            }
            int x = r.x - view.x;
            Component c = tree.getCellRenderer().getTreeCellRendererComponent(tree, p.getLastPathComponent(), false, true,
                    false, row, false);
            g2.setColor(background);
            g2.fillRect(0, tops[i], getWidth(), heights[i]);
            renderers.paintComponent(g2, c, this, x, tops[i], r.width, heights[i], true);
            if (open != null && (tree.getShowsRootHandles() || p.getPathCount() > (tree.isRootVisible() ? 1 : 2))) {
                int mid = x - indent + 1;
                open.paintIcon(this, g2, mid - open.getIconWidth() / 2, tops[i] + (heights[i] - open.getIconHeight()) / 2);
            }
        }
        // the shadow below, as VS Code's
        g2.setPaint(new GradientPaint(0, rows, new Color(0, 0, 0, Colors.isDark() ? 90 : 40), 0, rows + shadow(),
                new Color(0, 0, 0, 0)));
        g2.fillRect(0, rows, getWidth(), shadow());
        g2.dispose();
    }

    /** Names of the shown parents, the outermost first (tests, E2E). */
    public static List<String> shown(JTree tree) {
        Object s = tree.getClientProperty(INSTALLED);
        List<String> out = new ArrayList<>();
        if (s instanceof StickyScroll && ((StickyScroll) s).isVisible()) {
            for (TreePath p : ((StickyScroll) s).paths) {
                out.add(String.valueOf(p.getLastPathComponent()));
            }
        }
        return out;
    }

    /** The tree has it (tests, E2E). */
    public static boolean installed(JTree tree) {
        return tree.getClientProperty(INSTALLED) instanceof StickyScroll;
    }

    /** Tops of the shown parents in the view (tests). */
    static int[] tops(JTree tree) {
        Object s = tree.getClientProperty(INSTALLED);
        return s instanceof StickyScroll ? ((StickyScroll) s).tops.clone() : new int[0];
    }
}
