package io.github.chris2011.netbeans.plugins.vscodelook.tabs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.BorderLayout;
import java.awt.event.MouseWheelEvent;
import java.awt.event.MouseWheelListener;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import org.junit.Test;

/** A row of tabs follows a touchpad to the pixel, a wheel makes it glide; NetBeans' own way comes back. */
public class TabScrollingTest {

    /** As NetBeans' tab displayer. */
    private static final class Displayer extends JPanel implements MouseWheelListener {
        int moved;

        Displayer(JTable table) {
            super(new BorderLayout());
            table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
            table.setTableHeader(null);
            add(new JScrollPane(table));
            table.addMouseWheelListener(this);
            addMouseWheelListener(this);
        }

        @Override
        public void mouseWheelMoved(MouseWheelEvent e) {
            moved++;
        }
    }

    private final JTable table = new JTable(1, 20);

    private int wheel(double rotation) {
        MouseWheelEvent e = new MouseWheelEvent(table, MouseWheelEvent.MOUSE_WHEEL, 0, 0, 5, 5, 5, 5, 0, false,
                MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, (int) rotation, rotation);
        for (MouseWheelListener l : table.getMouseWheelListeners()) {
            l.mouseWheelMoved(e);
        }
        return x();
    }

    private int x() {
        return ((JViewport) table.getParent()).getViewPosition().x;
    }

    @Test
    public void followsTheTouchpadAndGlides() throws Exception {
        Displayer d = new Displayer(table);
        int[] x = new int[4];
        SwingUtilities.invokeAndWait(() -> {
            table.setRowHeight(30);
            d.setSize(300, 40);
            d.doLayout();
            d.getComponent(0).doLayout();
            table.setSize(table.getPreferredSize());
            TabScrolling.install(table);
            for (int i = 0; i < 10; i++) {
                x[0] = wheel(0.005); // less than half a pixel each
            }
            x[1] = wheel(0.1);
            x[2] = wheel(1);
        });
        assertTrue("small moves add up: " + x[0], x[0] == 4 || x[0] == 5);
        assertEquals(x[0] + 9, x[1], 1);
        assertEquals("a step of the wheel glides", x[1], x[2], 1);
        Thread.sleep(500);
        SwingUtilities.invokeAndWait(() -> x[3] = x());
        assertEquals(x[1] + 90, x[3], 1);
        assertEquals(0, d.moved);

        SwingUtilities.invokeAndWait(() -> {
            TabScrolling.uninstall(table);
            wheel(1);
        });
        assertEquals("NetBeans scrolls again", 1, d.moved);
    }
}
