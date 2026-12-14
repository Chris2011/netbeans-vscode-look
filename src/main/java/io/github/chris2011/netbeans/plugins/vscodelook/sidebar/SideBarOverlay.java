package io.github.chris2011.netbeans.plugins.vscodelook.sidebar;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.RoundedPanes;
import java.awt.AWTEvent;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Font;
import java.awt.Point;
import java.awt.Toolkit;
import java.awt.event.AWTEventListener;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.SwingUtilities;

/**
 * A side bar view shown on hover (option "Hover Opens Views", SPEC.md 2.2): it lies over the editor next to the
 * activity bar instead of pushing the layout aside, and closes on a click anywhere else or on Esc. Clicking the
 * activity bar icon docks the view as usual.
 */
public final class SideBarOverlay {

    static final int DEFAULT_WIDTH = 300;
    private static JPanel panel;
    private static JRootPane root;
    private static String viewId;
    private static final AWTEventListener OUTSIDE = e -> {
        if (panel == null) {
            return;
        }
        if (e instanceof MouseEvent && e.getID() == MouseEvent.MOUSE_PRESSED) {
            Component c = ((MouseEvent) e).getComponent();
            if (c == null || !SwingUtilities.isDescendingFrom(c, panel)) {
                SwingUtilities.invokeLater(SideBarOverlay::close);
            }
        } else if (e instanceof KeyEvent && e.getID() == KeyEvent.KEY_PRESSED
                && ((KeyEvent) e).getKeyCode() == KeyEvent.VK_ESCAPE) {
            SwingUtilities.invokeLater(SideBarOverlay::close);
        }
    };

    private SideBarOverlay() {
    }

    /** Hover over an activity bar icon: shows the view over the editor (unless the side bar shows it already). */
    public static void peek(String view) {
        peek(view, io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar.installed());
    }

    /** Hover over an icon of {@code anchor} (the activity bar or the column holding the icon). */
    public static void peek(String view, JComponent anchor) {
        SideBar bar = SideBar.get();
        if (bar == null || anchor == null || SwingUtilities.getRootPane(anchor) == null || SideBar.isShowing(view)
                || view.equals(viewId)) {
            return;
        }
        int width = bar.isShowing() ? bar.getWidth() : DEFAULT_WIDTH;
        show(SwingUtilities.getRootPane(anchor), anchor, bar.view(view), SideBar.TITLES.get(view), width);
        viewId = view;
    }

    /** Shows {@code content} at the right edge of {@code anchor}, as high as the anchor. */
    public static void show(JRootPane rootPane, JComponent anchor, JComponent content, String title, int width) {
        close();
        root = rootPane;
        panel = new JPanel(new BorderLayout());
        panel.setBorder(new RoundedPanes.CardBorder());
        panel.setBackground(Colors.color("SideBar.background", "#181818", "#F8F8F8"));
        JLabel header = new JLabel(title == null ? "" : title.toUpperCase(java.util.Locale.ROOT));
        header.setFont(header.getFont().deriveFont(Font.BOLD, header.getFont().getSize2D() - 1f));
        header.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
        panel.add(header, BorderLayout.NORTH);
        panel.add(content, BorderLayout.CENTER);
        content.setVisible(true);
        JLayeredPane layers = rootPane.getLayeredPane();
        Point at = SwingUtilities.convertPoint(anchor.getParent(), anchor.getX() + anchor.getWidth(), anchor.getY(), layers);
        panel.setBounds(at.x, at.y, width, anchor.getHeight());
        layers.add(panel, JLayeredPane.PALETTE_LAYER);
        panel.validate();
        layers.repaint(panel.getBounds());
        Toolkit.getDefaultToolkit().addAWTEventListener(OUTSIDE, AWTEvent.MOUSE_EVENT_MASK | AWTEvent.KEY_EVENT_MASK);
    }

    /** Removes the overlay; the view component is free again for the side bar. */
    public static void close() {
        Toolkit.getDefaultToolkit().removeAWTEventListener(OUTSIDE);
        if (panel != null && root != null) {
            JLayeredPane layers = root.getLayeredPane();
            java.awt.Rectangle r = panel.getBounds();
            layers.remove(panel);
            panel.removeAll();
            layers.repaint(r);
        }
        panel = null;
        root = null;
        viewId = null;
    }

    public static boolean isShowing() {
        return panel != null && panel.isShowing();
    }

    /** The view shown on hover, or null (tests, E2E). */
    public static String view() {
        return viewId;
    }
}
