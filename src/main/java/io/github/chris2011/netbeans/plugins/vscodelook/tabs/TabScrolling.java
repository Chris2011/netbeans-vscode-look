package io.github.chris2011.netbeans.plugins.vscodelook.tabs;

import com.formdev.flatlaf.util.Animator;
import com.formdev.flatlaf.util.CubicBezierEasing;
import java.awt.Component;
import java.awt.Point;
import java.awt.event.MouseWheelEvent;
import java.awt.event.MouseWheelListener;
import javax.swing.JTable;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;

/**
 * Scrolls a row of editor tabs as FlatLaf scrolls its tabs (SPEC.md 2z): it follows the fingers on a touchpad to the pixel,
 * and glides with a mouse wheel. NetBeans moves it by whole tabs, and only when a full step of the wheel is reached.
 */
final class TabScrolling implements MouseWheelListener {

    /** Client property of a table: its scrolling. */
    private static final String OURS = "vscodelook.tabScrolling";
    /** One step of the wheel, in heights of a tab. */
    private static final int STEP = 3;

    private final JTable table;
    /** The part of NetBeans that holds the table and is its listener. */
    private final MouseWheelListener before;
    /** With the part of a pixel that slow moves add up. */
    private double x;
    private double from;
    private double to;
    private final Animator glide = new Animator(200, f -> move(from + (to - from) * f));

    private TabScrolling(JTable table, MouseWheelListener before) {
        this.table = table;
        this.before = before;
        glide.setInterpolator(new CubicBezierEasing(0.5f, 0.5f, 0.5f, 1));
    }

    static void install(JTable table) {
        if (table.getClientProperty(OURS) != null) {
            return;
        }
        for (MouseWheelListener l : table.getMouseWheelListeners()) {
            if (l instanceof Component && SwingUtilities.isDescendingFrom(table, (Component) l)) {
                TabScrolling ours = new TabScrolling(table, l);
                table.putClientProperty(OURS, ours);
                replace(table, l, ours);
                replace((Component) l, l, ours); // the free place beside the tabs
            }
        }
    }

    static void uninstall(JTable table) {
        if (table.getClientProperty(OURS) instanceof TabScrolling) {
            TabScrolling ours = (TabScrolling) table.getClientProperty(OURS);
            ours.glide.stop();
            table.putClientProperty(OURS, null);
            replace(table, ours, ours.before);
            replace((Component) ours.before, ours, ours.before);
        }
    }

    private static void replace(Component c, MouseWheelListener old, MouseWheelListener now) {
        c.removeMouseWheelListener(old);
        c.addMouseWheelListener(now);
    }

    @Override
    public void mouseWheelMoved(MouseWheelEvent e) {
        JViewport view = table.getParent() instanceof JViewport ? (JViewport) table.getParent() : null;
        if (view == null || table.getRowCount() != 1 || table.getWidth() <= view.getWidth()) {
            before.mouseWheelMoved(e); // tabs below each other
            return;
        }
        double rotation = e.getPreciseWheelRotation();
        int now = view.getViewPosition().x;
        if (Math.round(x) != now) { // moved by something else
            x = now;
        }
        double end = (glide.isRunning() ? to : x) + rotation * STEP * table.getRowHeight();
        end = Math.max(0, Math.min(table.getWidth() - view.getWidth(), end));
        if (rotation == Math.rint(rotation)) {
            from = x;
            to = end;
            glide.restart();
        } else {
            glide.cancel();
            move(end);
        }
        e.consume();
    }

    private void move(double now) {
        x = now;
        if (table.getParent() instanceof JViewport) {
            JViewport view = (JViewport) table.getParent();
            view.setViewPosition(new Point((int) Math.round(x), view.getViewPosition().y));
        }
    }
}
