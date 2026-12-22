package io.github.chris2011.netbeans.plugins.vscodelook.tabs;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.geom.Ellipse2D;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.event.ChangeListener;
import org.netbeans.swing.tabcontrol.TabData;
import org.netbeans.swing.tabcontrol.TabDisplayer;
import org.openide.loaders.DataObject;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/**
 * An editor tab with changes that are not saved has a dot in place of its cross, as in VS Code (SPEC.md 2z); under the mouse
 * the cross is back. The dots are painted by a component that lies over the row of tabs and lets the mouse through. It knows
 * both kinds of NetBeans' tabs: the usual ones, and the table of the document tabs that have options (rows, folder names, ...).
 * All on the EDT.
 */
public final class UnsavedTabs {

    /** Size of the cross. */
    private static final int CROSS = 16;
    private static final List<Dots> ALL = new ArrayList<>();
    private static boolean installed;

    private static final ChangeListener MODIFIED = e -> SwingUtilities.invokeLater(() -> {
        ALL.forEach(Component::repaint);
        PinnedArea.update();
    });
    private static final PropertyChangeListener WINDOWS = e -> {
        if (TopComponent.Registry.PROP_TC_OPENED.equals(e.getPropertyName()) || TopComponent.Registry.PROP_ACTIVATED.equals(e.getPropertyName())) {
            SwingUtilities.invokeLater(UnsavedTabs::cover);
        }
    };

    private UnsavedTabs() {
    }

    public static void install() {
        uninstall();
        DataObject.getRegistry().addChangeListener(MODIFIED);
        TopComponent.getRegistry().addPropertyChangeListener(WINDOWS);
        installed = true;
        cover();
    }

    public static void uninstall() {
        DataObject.getRegistry().removeChangeListener(MODIFIED);
        TopComponent.getRegistry().removePropertyChangeListener(WINDOWS);
        installed = false;
        for (Dots d : new ArrayList<>(ALL)) {
            if (d.getParent() != null) {
                Container host = d.getParent();
                host.remove(d);
                host.repaint();
            }
        }
        ALL.clear();
    }

    /** Every row of editor tabs gets its dots; again after a new look and feel, which takes out what lies on them. */
    public static void cover() {
        if (!installed) {
            return;
        }
        ALL.removeIf(d -> d.getParent() == null || !d.getParent().isDisplayable());
        for (TopComponent tc : new ArrayList<>(TopComponent.getRegistry().getOpened())) {
            JComponent row = tc.isShowing() && WindowManager.getDefault().isOpenedEditorTopComponent(tc) ? tabs(tc) : null;
            if (row != null && ALL.stream().noneMatch(d -> d.getParent() == row)) {
                Dots d = new Dots(row);
                row.add(d);
                ALL.add(d);
                d.fit();
            }
        }
    }

    /** The component that paints the tabs around {@code tc}. */
    static JComponent tabs(TopComponent tc) {
        Component from = tc;
        for (Container c = tc.getParent(); c != null; from = c, c = c.getParent()) {
            for (Component child : c.getComponents()) {
                JComponent row = child == from ? null : row(child);
                if (row != null) {
                    return row;
                }
            }
        }
        return null;
    }

    private static JComponent row(Component c) {
        if (c instanceof TabDisplayer) {
            return ((TabDisplayer) c).getType() == TabDisplayer.TYPE_EDITOR ? (JComponent) c : null;
        }
        if (c instanceof JTable && ((JTable) c).getRowCount() > 0 && ((JTable) c).getColumnCount() > 0
                && ((JTable) c).getValueAt(0, 0) instanceof TabData) {
            return (JComponent) c;
        }
        if (c instanceof Container && !(c instanceof TopComponent)) {
            for (Component child : ((Container) c).getComponents()) {
                JComponent row = row(child);
                if (row != null) {
                    return row;
                }
            }
        }
        return null;
    }

    static boolean isUnsaved(Component tab) {
        DataObject d = tab instanceof TopComponent ? ((TopComponent) tab).getLookup().lookup(DataObject.class) : null;
        return d != null && d.isModified();
    }

    /** E2E: names of the files whose tabs have a dot now, painted into {@code g}. */
    public static List<String> probe() {
        List<String> out = new ArrayList<>();
        for (Dots d : ALL) {
            if (d.isShowing()) {
                d.each((tab, cross, back, front) -> out.add(((TopComponent) tab).getLookup().lookup(DataObject.class).getPrimaryFile().getNameExt()));
            }
        }
        return out;
    }

    /** Width a dot needs in a tab without a cross. */
    static int space() {
        return installed ? Zoom.scale(CROSS) : 0;
    }

    /** The dot of a tab of a table that is painted at another place. */
    static void paintDot(Graphics g, JTable t, int column, Rectangle at) {
        Component tab = ((TabData) t.getValueAt(0, column)).getComponent();
        if (installed && isUnsaved(tab)) {
            Dots.cell(t, 0, column, at, tab, (c, cross, back, front) -> Dots.paint(g, cross, back, front));
        }
    }

    private interface Dot {
        void at(Component tab, Rectangle cross, Color back, Color front);
    }

    private static final class Dots extends JComponent {
        private final JComponent row;

        /** Right edge of the cross to that of the tab, as NetBeans' FlatLaf tabs have it. */
        private static int pad() {
            java.awt.Insets i = UIManager.getInsets("EditorTab.tabInsets");
            return i == null ? Zoom.scale(4) : Math.max(0, i.right - 2);
        }

        Dots(JComponent row) {
            this.row = row;
            setName("unsaved.dots");
            row.addComponentListener(new ComponentAdapter() {
                @Override
                public void componentResized(ComponentEvent e) {
                    fit();
                }
            });
        }

        void fit() {
            setBounds(0, 0, row.getWidth(), row.getHeight());
        }

        @Override
        public boolean contains(int x, int y) {
            return false; // the mouse is for the tabs
        }

        @Override
        protected void paintComponent(Graphics g0) {
            each((tab, r, back, front) -> paint(g0, r, back, front));
        }

        static void paint(Graphics g0, Rectangle r, Color back, Color front) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(back);
            g.fillRect(r.x, r.y, r.width, r.height);
            g.setColor(front);
            double d = Zoom.scale(9);
            g.fill(new Ellipse2D.Double(r.getCenterX() - d / 2, r.getCenterY() - d / 2, d, d));
            g.dispose();
        }

        /** Every tab that is not saved, but for the one with the mouse on its cross. */
        void each(Dot dot) {
            if (row instanceof JTable) {
                JTable t = (JTable) row;
                for (int r = 0; r < t.getRowCount(); r++) {
                    for (int c = 0; c < t.getColumnCount(); c++) {
                        Object v = t.getValueAt(r, c);
                        Rectangle at = t.getCellRect(r, c, true);
                        if (at.width > 0 && v instanceof TabData && isUnsaved(((TabData) v).getComponent())) { // else in the area of the pinned ones
                            cell(t, r, c, at, ((TabData) v).getComponent(), dot);
                        }
                    }
                }
                return;
            }
            TabDisplayer t = (TabDisplayer) row;
            Point mouse = row.getMousePosition(true);
            for (int i = 0; i < t.getModel().size(); i++) {
                Component tab = t.getModel().getTab(i).getComponent();
                Rectangle r = isUnsaved(tab) ? t.getTabRect(i, new Rectangle()) : null;
                if (r == null || r.width <= 0) { // scrolled away
                    continue;
                }
                int size = Zoom.scale(CROSS);
                Rectangle cross = new Rectangle(r.x + r.width - size - pad(), r.y + (r.height - size) / 2, size, size);
                if (mouse == null || !cross.contains(mouse)) {
                    boolean selected = t.getSelectionModel().getSelectedIndex() == i;
                    dot.at(tab, cross, selected ? Colors.color(t.isActive() ? "EditorTab.activeBackground" : "EditorTab.selectedBackground", "#1F1F1F", "#FFFFFF")
                            : mouse != null && r.contains(mouse) ? Colors.color("EditorTab.hoverBackground", "#1F1F1F", "#FFFFFF")
                            : Colors.color("EditorTab.background", "#181818", "#FAFAFD"),
                            Colors.color(selected ? "EditorTab.selectedForeground" : "EditorTab.foreground", "#FFFFFF", "#202020"));
                }
            }
        }

        /** Asks the renderer of the table: it knows its colors and where the cross is. */
        private static void cell(JTable t, int r, int c, Rectangle at, Component tab, Dot dot) {
            Component painted = t.prepareRenderer(t.getCellRenderer(r, c), r, c);
            if (!(painted instanceof Container)) {
                return;
            }
            painted.setSize(at.width, at.height);
            painted.doLayout();
            Color front = Colors.color("nb.multitabs.selectedForeground", "#FFFFFF", "#202020");
            Rectangle cross = null;
            for (Component child : ((Container) painted).getComponents()) {
                if (child instanceof JLabel) {
                    front = child.getForeground();
                } else if (child instanceof AbstractButton) {
                    if (((AbstractButton) child).getModel().isRollover()) {
                        return;
                    }
                    cross = child.isVisible() ? child.getBounds() : null;
                }
            }
            int size = Zoom.scale(CROSS);
            cross = cross != null ? cross : new Rectangle(at.width - size - pad(), 0, size, at.height); // a pinned one has no cross
            int h = Math.min(cross.height, Math.max(size, cross.width)); // not over the line at the edge of the tab
            dot.at(tab, new Rectangle(at.x + cross.x, at.y + cross.y + (cross.height - h) / 2, cross.width, h), painted.getBackground(), front);
        }
    }
}
