package io.github.chris2011.netbeans.plugins.vscodelook.tabs;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.Graphics;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.InputEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiPredicate;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.TableColumnModelEvent;
import javax.swing.event.TableColumnModelListener;
import javax.swing.table.TableColumn;
import org.netbeans.swing.tabcontrol.TabData;
import org.openide.loaders.DataObject;
import org.openide.util.Utilities;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/**
 * The pinned tabs in an area of their own left of the other tabs, as in a browser (SPEC.md 2z): it stays while those are
 * scrolled. For NetBeans' document tabs with options (folder name, project color, ...) in one row: these are a table with one
 * column for each tab. The area lies beside it and paints the pinned tabs as the table would; their columns have no width.
 * The plain tabs have no place for it, there the pinned ones are only the first. All on the EDT.
 */
public final class PinnedArea extends JPanel {

    /** Client property of a table: its area. */
    private static final String AREA = "vscodelook.pinnedArea";

    private final JTable table;
    private final Map<TableColumn, Integer> widths = new WeakHashMap<>();
    private boolean hiding;
    private int hover = -1;
    /** How far the other tabs are scrolled. */
    private int scrolled;
    /** NetBeans scrolls to the active tab whenever its tabs change; a pinned one is at the left end, so all would jump there. */
    private final ChangeListener stay = e -> {
        JViewport view = (JViewport) e.getSource();
        int before = scrolled;
        scrolled = view.getViewPosition().x;
        int first = pinned().size();
        int active = table().getSelectedColumn();
        if (scrolled == 0 && active >= 0 && active < first && first < table().getColumnCount()
                && before > table().getColumnModel().getColumn(first).getWidth() // else a step of the arrow or the wheel
                && !(EventQueue.getCurrentEvent() instanceof InputEvent)) {
            scrolled = before;
            SwingUtilities.invokeLater(() -> view.setViewPosition(new Point(before, 0)));
        }
    };

    private final TableColumnModelListener columns = new TableColumnModelListener() {
        @Override
        public void columnMarginChanged(ChangeEvent e) { // NetBeans gives every column the width of its tab, again and again
            hidePinned();
        }

        @Override
        public void columnAdded(TableColumnModelEvent e) {
            // its width comes next
        }

        @Override
        public void columnRemoved(TableColumnModelEvent e) {
            // the others stay as they are
        }

        @Override
        public void columnMoved(TableColumnModelEvent e) {
            // not in tabs
        }

        @Override
        public void columnSelectionChanged(ListSelectionEvent e) {
            repaint();
        }
    };

    private PinnedArea(JTable table) {
        this.table = table;
        setName("pinned.tabs");
        setOpaque(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        getAccessibleContext().setAccessibleName("Pinned tabs");
        setToolTipText("");
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                TopComponent tc = at(e.getPoint());
                if (tc != null && SwingUtilities.isLeftMouseButton(e)) {
                    activate(tc);
                }
                popup(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                popup(e);
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                hover(indexAt(e.getPoint()));
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hover(-1);
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        table.getColumnModel().addColumnModelListener(columns);
    }

    /** Every row of editor tabs shows its pinned ones in the area; it goes when none is pinned. */
    static void update() {
        for (TopComponent tc : new ArrayList<>(TopComponent.getRegistry().getOpened())) {
            JComponent row = tc.isShowing() && WindowManager.getDefault().isOpenedEditorTopComponent(tc) ? UnsavedTabs.tabs(tc) : null;
            if (row instanceof JTable) {
                TabScrolling.install((JTable) row);
            }
            PinnedArea area = row == null ? null : (PinnedArea) row.getClientProperty(AREA);
            if (area == null && row instanceof JTable && ((JTable) row).getRowCount() == 1) {
                area = beside((JTable) row);
            }
            if (area != null) {
                area.refresh();
            }
        }
    }

    static void uninstall() {
        for (TopComponent tc : new ArrayList<>(TopComponent.getRegistry().getOpened())) {
            JComponent row = tc.isShowing() ? UnsavedTabs.tabs(tc) : null;
            if (row instanceof JTable) {
                TabScrolling.uninstall((JTable) row);
            }
            PinnedArea area = row == null ? null : (PinnedArea) row.getClientProperty(AREA);
            if (area != null) {
                area.table.getColumnModel().removeColumnModelListener(area.columns);
                if (area.table.getParent() instanceof JViewport) {
                    ((JViewport) area.table.getParent()).removeChangeListener(area.stay);
                }
                area.refresh(); // nothing is pinned any more
                area.getParent().remove(area);
                row.putClientProperty(AREA, null);
            }
        }
    }

    /** Null where there is no free place at the left. */
    private static PinnedArea beside(JTable table) {
        Container scroll = table.getParent() instanceof JViewport ? table.getParent().getParent() : null;
        Container row = scroll == null ? null : scroll.getParent();
        if (row == null || !(row.getLayout() instanceof BorderLayout)
                || ((BorderLayout) row.getLayout()).getLayoutComponent(BorderLayout.WEST) != null) {
            return null;
        }
        PinnedArea area = new PinnedArea(table);
        table.putClientProperty(AREA, area);
        row.add(area, BorderLayout.WEST);
        ((JViewport) table.getParent()).addChangeListener(area.stay);
        return area;
    }

    private void refresh() {
        for (int c = 0; c < table.getColumnCount(); c++) {
            TableColumn column = table.getColumnModel().getColumn(c);
            Integer width = widths.get(column);
            if (width != null && column.getMaxWidth() == 0 && !PinnedTabs.isPinned(tab(c))) { // no longer pinned
                hiding = true;
                column.setMaxWidth(width);
                column.setMinWidth(width);
                column.setPreferredWidth(width);
                column.setWidth(width);
                hiding = false;
            }
        }
        hidePinned();
    }

    private void hidePinned() {
        if (hiding) {
            return;
        }
        hiding = true;
        try {
            for (int c = 0; c < table.getColumnCount(); c++) {
                TableColumn column = table.getColumnModel().getColumn(c);
                if (PinnedTabs.isPinned(tab(c))) {
                    if (column.getWidth() > 0) {
                        widths.put(column, column.getWidth());
                    }
                    column.setMinWidth(0);
                    column.setPreferredWidth(0);
                    column.setMaxWidth(0);
                    column.setWidth(0);
                }
            }
        } finally {
            hiding = false;
        }
        setVisible(!pinned().isEmpty());
        revalidate();
        repaint();
    }

    private JTable table() { // for the listener above, which is made before the field is set
        return table;
    }

    private TopComponent tab(int column) {
        Object v = column < table.getColumnCount() && table.getRowCount() > 0 ? table.getValueAt(0, column) : null;
        return v instanceof TabData && ((TabData) v).getComponent() instanceof TopComponent ? (TopComponent) ((TabData) v).getComponent() : null;
    }

    /** The columns of the pinned tabs. */
    private List<Integer> pinned() {
        List<Integer> out = new ArrayList<>();
        for (int c = 0; c < table.getColumnCount(); c++) {
            if (PinnedTabs.isPinned(tab(c))) {
                out.add(c);
            }
        }
        return out;
    }

    /** Goes over the pinned tabs from the left until {@code of} is true: column and place of that one. */
    private int each(int width, BiPredicate<Integer, Rectangle> of) {
        List<Integer> all = pinned();
        int[] w = new int[all.size()];
        int sum = 0;
        for (int i = 0; i < w.length; i++) {
            Component c = table.prepareRenderer(table.getCellRenderer(0, all.get(i)), 0, all.get(i));
            w[i] = c.getPreferredSize().width + (UnsavedTabs.isUnsaved(tab(all.get(i))) ? UnsavedTabs.space() : 0);
            sum += w[i];
        }
        int x = 0;
        for (int i = 0; i < w.length; i++) {
            int shown = sum > width ? w[i] * width / sum : w[i]; // too many: each is narrower and cuts its text
            if (of.test(all.get(i), new Rectangle(x, 0, shown, table.getHeight()))) {
                return all.get(i);
            }
            x += shown;
        }
        return -1;
    }

    /** Space for the line at the right end. */
    private static int line() {
        return Zoom.scale(4);
    }

    @Override
    public Dimension getPreferredSize() {
        int[] right = {0};
        int half = getParent() == null || getParent().getWidth() == 0 ? Integer.MAX_VALUE / 4096 : getParent().getWidth() / 2;
        each(half, (c, r) -> {
            right[0] = r.x + r.width;
            return false;
        });
        return new Dimension(right[0] + line(), table.getPreferredSize().height);
    }

    @Override
    protected void paintComponent(Graphics g) {
        each(getWidth() - line(), (c, r) -> {
            Component tab = table.prepareRenderer(table.getCellRenderer(0, c), 0, c);
            if (c == hover && !table.isCellSelected(0, c)) {
                tab.setBackground(Colors.color("nb.multitabs.hoverBackground", "#1F1F1F", "#FFFFFF"));
            }
            tab.setSize(r.width, r.height);
            tab.doLayout(); // its icon and name; painting it does not
            SwingUtilities.paintComponent(g, tab, this, r);
            UnsavedTabs.paintDot(g, table, c, r);
            return false;
        });
        g.setColor(Colors.color("Component.borderColor", "#454545", "#C8C8C8"));
        g.fillRect(getWidth() - line() / 2, getHeight() / 5, Math.max(1, Zoom.scale(1)), getHeight() * 3 / 5);
    }

    private int indexAt(Point p) {
        return each(getWidth() - line(), (c, r) -> r.contains(p));
    }

    private TopComponent at(Point p) {
        int c = indexAt(p);
        return c < 0 ? null : tab(c);
    }

    private void hover(int column) {
        if (column != hover) {
            hover = column;
            repaint();
        }
    }

    /** NetBeans scrolls to the column of the tab, which is at the left end: the other tabs go back to where they were. */
    private void activate(TopComponent tc) {
        JViewport view = (JViewport) SwingUtilities.getAncestorOfClass(JViewport.class, table);
        Point before = view == null ? null : view.getViewPosition();
        tc.requestActive();
        if (before != null) {
            SwingUtilities.invokeLater(() -> SwingUtilities.invokeLater(() -> view.setViewPosition(before)));
        }
    }

    private void popup(MouseEvent e) {
        TopComponent tc = e.isPopupTrigger() ? at(e.getPoint()) : null;
        if (tc != null) {
            tc.requestActive();
            Utilities.actionsToPopup(tc.getActions(), tc.getLookup()).show(this, e.getX(), e.getY());
        }
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        TopComponent tc = at(e.getPoint());
        return tc == null ? null : tc.getToolTipText();
    }

    // ---- E2E -----------------------------------------------------------------------------------------------

    /** The area of the row {@code tc} is in; null without one. */
    private static PinnedArea of(TopComponent tc) {
        JComponent row = UnsavedTabs.tabs(tc);
        return row == null ? null : (PinnedArea) row.getClientProperty(AREA);
    }

    /** Names of the tabs in the area, whether it is left of the others, and how many tabs have no width there. */
    public static String probe(TopComponent tc) {
        PinnedArea a = of(tc);
        if (a == null) {
            return "no area";
        }
        List<String> names = new ArrayList<>();
        a.each(a.getWidth() - line(), (c, r) -> {
            names.add(r.width > 0 ? a.tab(c).getLookup().lookup(DataObject.class).getPrimaryFile().getName() : "no width");
            return false;
        });
        int gone = 0;
        for (int c = 0; c < a.table.getColumnCount(); c++) {
            gone += a.table.getColumnModel().getColumn(c).getWidth() == 0 ? 1 : 0;
        }
        Point others = SwingUtilities.convertPoint(a.table.getParent(), 0, 0, a.getParent());
        return names + (a.isVisible() ? a.getWidth() > 0 && a.getX() + a.getWidth() <= others.x ? " at the left" : " elsewhere" : " hidden") + ", without width " + gone;
    }

    /** Scrolls the other tabs to their end. */
    public static void scrollToEnd(TopComponent tc) {
        JTable t = of(tc).table;
        ((JViewport) t.getParent()).setViewPosition(new Point(Math.max(0, t.getWidth() - t.getParent().getWidth()), 0));
    }

    /** E2E: the wheel over the tabs. */
    public static void wheel(TopComponent tc, double rotation) {
        JComponent row = UnsavedTabs.tabs(tc);
        row.dispatchEvent(new java.awt.event.MouseWheelEvent(row, MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(), 0, 5, 5, 5, 5, 0, false,
                java.awt.event.MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, (int) rotation, rotation));
    }

    /** How far the other tabs are scrolled. */
    public static int scrolled(TopComponent tc) {
        return ((JViewport) of(tc).table.getParent()).getViewPosition().x;
    }

    /** Presses the mouse on the tab with this number. */
    public static void press(TopComponent tc, int number) {
        PinnedArea a = of(tc);
        int column = a.pinned().get(number);
        a.each(a.getWidth() - line(), (c, r) -> {
            if (c == column) {
                a.dispatchEvent(new MouseEvent(a, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(), MouseEvent.BUTTON1_DOWN_MASK,
                        (int) r.getCenterX(), (int) r.getCenterY(), 1, false, MouseEvent.BUTTON1));
            }
            return c == column;
        });
    }
}
