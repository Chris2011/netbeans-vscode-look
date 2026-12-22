package io.github.chris2011.netbeans.plugins.vscodelook.common;

import io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.MouseInfo;
import java.awt.Point;
import java.awt.PointerInfo;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Popup;
import javax.swing.PopupFactory;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/** A card with details and links next to what the mouse is on, as VS Code's hovers. One at a time; gone when the mouse left both. */
public final class HoverCard {

    /** How long the mouse rests before a card comes, in ms. */
    public static final int DELAY = 500;
    private static Popup popup;
    private static JComponent card;
    private static JComponent owner;
    private static final Timer WATCH = new Timer(200, e -> hideWhenAway());

    private HoverCard() {
    }

    /** Shows {@code content} below {@code area} (in {@code target}), above it where the screen ends. */
    public static void show(JComponent target, JComponent content, Rectangle area) {
        hide();
        card = content;
        Point p = new Point(area.x, area.y + area.height + Zoom.scale(2));
        SwingUtilities.convertPointToScreen(p, target);
        Rectangle screen = target.getGraphicsConfiguration().getBounds();
        if (p.y + card.getPreferredSize().height > screen.y + screen.height) {
            p.y -= area.height + 2 * Zoom.scale(2) + card.getPreferredSize().height;
        }
        p.x = Math.max(screen.x, Math.min(p.x, screen.x + screen.width - card.getPreferredSize().width));
        popup = PopupFactory.getSharedInstance().getPopup(target, card, p.x, p.y);
        popup.show();
        owner = target;
        WATCH.start();
    }

    public static void hide() {
        WATCH.stop();
        if (popup != null) {
            popup.hide();
        }
        popup = null;
        card = null;
        owner = null;
    }

    /** The card shown, or null. */
    public static JComponent shown() {
        return card;
    }

    private static void hideWhenAway() {
        PointerInfo pointer = MouseInfo.getPointerInfo();
        if (card == null || owner == null || pointer == null) {
            hide();
            return;
        }
        Point m = pointer.getLocation();
        if (!over(card, m) && !over(owner, m)) {
            hide();
        }
    }

    private static boolean over(Component c, Point screen) {
        if (!c.isShowing()) {
            return false;
        }
        Point p = new Point(screen);
        SwingUtilities.convertPointFromScreen(p, c);
        return c.contains(p);
    }

    // ---- its parts, from top to bottom ----------------------------------------------------------------

    public static JPanel card(String name) {
        JPanel card = new JPanel();
        card.setName(name);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBackground(Colors.color("PopupMenu.background", "#1F1F1F", "#FFFFFF"));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Colors.color("PopupMenu.borderColor", "#454545", "#C8C8C8")),
                BorderFactory.createEmptyBorder(Zoom.scale(6), Zoom.scale(8), Zoom.scale(6), Zoom.scale(8))));
        return card;
    }

    public static JLabel title(String name, String text) {
        JLabel l = text(name, text);
        l.setFont(l.getFont().deriveFont(Font.BOLD));
        return l;
    }

    public static JLabel text(String name, String text) {
        JLabel l = new JLabel();
        l.putClientProperty("html.disable", Boolean.TRUE); // a commit message or a command line is no markup
        l.setText(text);
        l.setName(name);
        l.setForeground(Colors.color("Label.foreground", "#CCCCCC", "#3B3B3B"));
        l.setBorder(BorderFactory.createEmptyBorder(Zoom.scale(2), 0, Zoom.scale(2), 0));
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }

    /** A line across the card, with room above and below. */
    public static JComponent line() {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createEmptyBorder(Zoom.scale(4), 0, Zoom.scale(4), 0),
                BorderFactory.createMatteBorder(1, 0, 0, 0, Colors.color("PopupMenu.borderColor", "#454545", "#C8C8C8"))));
        int h = Zoom.scale(8) + 1;
        p.setPreferredSize(new java.awt.Dimension(0, h));
        p.setMaximumSize(new java.awt.Dimension(Integer.MAX_VALUE, h));
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        return p;
    }

    /** Hides the card and runs {@code r}. */
    public static JLabel link(String name, String text, Runnable r) {
        JLabel l = new JLabel(text);
        l.setName(name);
        l.setForeground(Colors.color("Component.linkColor", "#4DAAFC", "#0069CC"));
        l.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        l.getAccessibleContext().setAccessibleName(text);
        l.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                hide();
                r.run();
            }
        });
        return l;
    }

    /** Links next to each other. */
    public static JComponent links(JLabel... links) {
        JPanel p = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 0, 0));
        p.setOpaque(false);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        for (JLabel l : links) {
            if (p.getComponentCount() > 0) {
                p.add(javax.swing.Box.createHorizontalStrut(Zoom.scale(16)));
            }
            p.add(l);
        }
        return p;
    }
}
