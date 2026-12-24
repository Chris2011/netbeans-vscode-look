package io.github.chris2011.netbeans.plugins.vscodelook.common;

import java.awt.AWTEvent;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.event.AWTEventListener;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import javax.swing.AbstractButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JTabbedPane;
import javax.swing.JTree;
import javax.swing.ToolTipManager;

/**
 * The hand cursor over what reacts to a click, as VS Code's pointer (SPEC.md 2z): buttons, drop-down lists, tabs and
 * the rows of lists and trees, in every window, and what reacts in NetBeans' status bar (line ending, notifications). Menu items keep the arrow, as in VS Code; a cursor a component set
 * itself stays.
 */
public final class HandCursor implements AWTEventListener {

    /** Set on a component whose hand cursor is ours, to take it back. */
    static final String OURS = "vscodelook.handCursor";
    private static final HandCursor INSTANCE = new HandCursor();
    private static final Cursor HAND = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR);

    private HandCursor() {
    }

    public static void install() {
        Toolkit.getDefaultToolkit().addAWTEventListener(INSTANCE, AWTEvent.MOUSE_EVENT_MASK | AWTEvent.MOUSE_MOTION_EVENT_MASK);
    }

    public static void uninstall() {
        Toolkit.getDefaultToolkit().removeAWTEventListener(INSTANCE);
    }

    @Override
    public void eventDispatched(AWTEvent event) {
        MouseEvent e = (MouseEvent) event;
        if (!(e.getComponent() instanceof JComponent)) {
            return;
        }
        JComponent c = (JComponent) e.getComponent();
        if (e.getID() == MouseEvent.MOUSE_ENTERED || e.getID() == MouseEvent.MOUSE_MOVED) {
            update(c, e.getPoint());
        } else if (e.getID() == MouseEvent.MOUSE_EXITED) {
            update(c, new Point(-1, -1)); // children inherit the cursor: a tab's content, a tree's cell editor
        }
    }

    /** Gives {@code c} the hand where {@code p} is clickable, and takes ours back elsewhere. */
    static void update(JComponent c, Point p) {
        boolean ours = Boolean.TRUE.equals(c.getClientProperty(OURS));
        if (clickable(c, p)) {
            if (!c.isCursorSet()) {
                c.setCursor(HAND);
                c.putClientProperty(OURS, Boolean.TRUE);
            }
        } else if (ours) {
            c.setCursor(null);
            c.putClientProperty(OURS, null);
        }
    }

    /** Whether a click at {@code p} does something there. */
    static boolean clickable(JComponent c, Point p) {
        if (!c.isEnabled() || c instanceof JMenuItem) {
            return false;
        }
        if (c instanceof AbstractButton) {
            return true;
        }
        if (c instanceof JComboBox) {
            return !((JComboBox<?>) c).isEditable();
        }
        if (c instanceof JTabbedPane) {
            return ((JTabbedPane) c).indexAtLocation(p.x, p.y) >= 0;
        }
        if (c instanceof JList) {
            JList<?> list = (JList<?>) c;
            int i = list.locationToIndex(p);
            Rectangle r = i < 0 ? null : list.getCellBounds(i, i);
            return r != null && r.contains(p);
        }
        if (c instanceof JTree) {
            JTree tree = (JTree) c;
            Rectangle r = tree.getRowBounds(tree.getClosestRowForLocation(p.x, p.y));
            return r != null && p.y >= r.y && p.y < r.y + r.height; // the whole width of the row, as VS Code
        }
        return c.contains(p) && listens(c) && inStatusLine(c);
    }

    /** Has a mouse listener of its own, not only the one of a tool tip. */
    private static boolean listens(JComponent c) {
        for (MouseListener l : c.getMouseListeners()) {
            if (!(l instanceof ToolTipManager)) {
                return true;
            }
        }
        return false;
    }

    private static boolean inStatusLine(Component c) {
        for (Component p = c.getParent(); p != null; p = p.getParent()) {
            if ("statusLine".equals(p.getName())) { // NetBeans' name for it
                return true;
            }
        }
        return false;
    }

    /** Whether {@code c} shows our hand. */
    public static boolean shows(Component c) {
        return c instanceof JComponent && Boolean.TRUE.equals(((JComponent) c).getClientProperty(OURS))
                && c.getCursor().getType() == Cursor.HAND_CURSOR;
    }
}
