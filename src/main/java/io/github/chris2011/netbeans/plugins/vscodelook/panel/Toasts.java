package io.github.chris2011.netbeans.plugins.vscodelook.panel;

import io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.LookRefresh;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.KeyboardFocusManager;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.ComponentListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.RootPaneContainer;
import javax.swing.SwingUtilities;
import org.openide.awt.NotificationDisplayer.Category;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/**
 * Notifications as toasts, like VS Code (SPEC.md 2z): at the bottom right of the active window, above its status bar,
 * at most {@link #MAX}; the newest at the bottom, a fourth one pushes the oldest away. They stay until closed. Show
 * Details opens the Notifications of the window (NetBeans' own in the main window) with the notification. All of them
 * stay in the Notifications; NetBeans gets them silent, so its balloon does not show as well ({@link NotificationLog}).
 */
public final class Toasts {

    public static final String KEY = "notifications.toasts";
    static final int MAX = 3;
    /** Longer details are cut, with Show Details for all of them. */
    static final int TEXT_MAX = 180;
    private static final String STACK = "vscodelook.toasts";
    /** Shown ones, oldest first (EDT). */
    private static final List<Toast> SHOWN = new ArrayList<>();

    private Toasts() {
    }

    public static boolean enabled() {
        return Settings.prefs().getBoolean(KEY, true);
    }

    static void later(NotificationLog.Entry e) {
        if (!GraphicsEnvironment.isHeadless()) {
            SwingUtilities.invokeLater(() -> show(e));
        }
    }

    static void hideLater(NotificationLog.Entry e) {
        if (!GraphicsEnvironment.isHeadless()) {
            SwingUtilities.invokeLater(() -> {
                for (Toast t : new ArrayList<>(SHOWN)) {
                    if (t.entry == e) {
                        close(t);
                    }
                }
            });
        }
    }

    /** Titles of the shown toasts, oldest first (tests, E2E). */
    public static List<String> shown() {
        List<String> out = new ArrayList<>();
        for (Toast t : SHOWN) {
            out.add(t.entry.title);
        }
        return out;
    }

    /** The shown toasts, oldest first (tests, E2E). */
    public static List<JComponent> components() {
        return new ArrayList<>(SHOWN);
    }

    /** The frame the user works in: the active one, the owner of an active dialog; else the main window. */
    static JFrame frame() {
        Window w = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
        while (w != null && !(w instanceof JFrame)) {
            w = w.getOwner();
        }
        if (w == null || !w.isShowing()) {
            Window main = WindowManager.getDefault().getMainWindow();
            w = main instanceof JFrame ? main : null;
        }
        return w != null && w.isShowing() ? (JFrame) w : null;
    }

    /** The Notifications of the project window the user works in; null: it is the main window. */
    static NotificationsView activeView() {
        JFrame frame = GraphicsEnvironment.isHeadless() || !SwingUtilities.isEventDispatchThread() ? null : frame();
        return frame == null ? null : find(frame.getContentPane(), NotificationsView.class);
    }

    static void show(NotificationLog.Entry e) {
        Window own = e.only() == null ? null : SwingUtilities.getWindowAncestor(e.only());
        JFrame frame = own instanceof JFrame ? (JFrame) own : frame();
        if (frame == null || !NotificationLog.entries().contains(e)) {
            return;
        }
        while (SHOWN.size() >= MAX) {
            close(SHOWN.get(0));
        }
        Toast t = new Toast(e, frame);
        SHOWN.add(t);
        Stack stack = stack(frame);
        stack.add(t);
        stack.place();
    }

    static void close(Toast t) {
        SHOWN.remove(t);
        Container parent = t.getParent();
        if (parent instanceof Stack) {
            parent.remove(t);
            ((Stack) parent).place();
        }
    }

    private static Stack stack(JFrame frame) {
        JLayeredPane layers = frame.getLayeredPane();
        Object s = layers.getClientProperty(STACK);
        if (s instanceof Stack) {
            return (Stack) s;
        }
        Stack stack = new Stack(frame);
        layers.putClientProperty(STACK, stack);
        layers.add(stack, JLayeredPane.PALETTE_LAYER);
        return stack;
    }

    /** Opens the Notifications of the frame with this notification: the project window's own, else NetBeans'. */
    static void reveal(NotificationLog.Entry e, JFrame frame) {
        e.markAsRead(true);
        NotificationsView own = frame == null ? null : find(frame.getContentPane(), NotificationsView.class);
        if (own != null) {
            own.reveal();
            own.select(e.title);
            return;
        }
        TopComponent center = WindowManager.getDefault().findTopComponent("NotificationCenterTopComponent");
        if (center != null) {
            center.open();
            center.requestActive();
        }
    }

    private static <T> T find(Container c, Class<T> type) {
        for (Component child : c.getComponents()) {
            if (type.isInstance(child)) {
                return type.cast(child);
            }
            if (child instanceof Container) {
                T found = find((Container) child, type);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>");
    }

    /** The details as shown: cut after {@link #TEXT_MAX} characters. */
    static String cut(String text) {
        return text.length() <= TEXT_MAX ? text : text.substring(0, TEXT_MAX).trim() + "…";
    }

    /** The toasts of one frame, in its layered pane at the bottom right. */
    private static final class Stack extends JPanel {
        private final JFrame frame;

        Stack(JFrame frame) {
            this.frame = frame;
            setOpaque(false);
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            ComponentListener resized = new ComponentAdapter() {
                @Override
                public void componentResized(ComponentEvent e) {
                    place();
                }
            };
            frame.getLayeredPane().addComponentListener(resized);
        }

        /** Height of the status bar: the widest low component at the bottom of the content pane, at any depth. */
        private int statusBar() {
            Container content = frame.getContentPane();
            return low(content, content, 0);
        }

        private static int low(Container content, Container c, int found) {
            for (Component child : c.getComponents()) {
                if (!child.isVisible()) {
                    continue;
                }
                java.awt.Rectangle r = SwingUtilities.convertRectangle(c, child.getBounds(), content);
                if (r.y + r.height >= content.getHeight() - 1 && r.height < content.getHeight() / 4
                        && r.width >= content.getWidth() / 2) {
                    found = Math.max(found, r.height);
                }
                if (child instanceof Container && r.y + r.height >= content.getHeight() - 1) {
                    found = low(content, (Container) child, found);
                }
            }
            return found;
        }

        void place() {
            if (getComponentCount() == 0) {
                setBounds(0, 0, 0, 0);
            } else {
                Dimension d = getPreferredSize();
                JLayeredPane layers = frame.getLayeredPane();
                int margin = Zoom.scale(10);
                setBounds(layers.getWidth() - d.width - margin, layers.getHeight() - statusBar() - margin - d.height,
                        d.width, d.height);
            }
            revalidate();
            repaint();
        }
    }

    /** One notification: severity, message, details, Show Details, close. */
    static final class Toast extends JPanel {
        final NotificationLog.Entry entry;
        private final JFrame frame;
        private final List<JLabel> texts = new ArrayList<>();
        private JLabel link;

        Toast(NotificationLog.Entry e, JFrame frame) {
            super(new BorderLayout(Zoom.scale(8), Zoom.scale(4)));
            this.entry = e;
            this.frame = frame;
            setOpaque(false);
            int gap = Zoom.scale(6);
            // room for the shadow below and the gap to the next one
            setBorder(BorderFactory.createEmptyBorder(Zoom.scale(10), Zoom.scale(16), Zoom.scale(8) + gap, Zoom.scale(8)));
            int width = Zoom.scale(340);

            JLabel severity = new JLabel(severity(e));
            severity.setVerticalAlignment(JLabel.TOP);
            add(severity, BorderLayout.WEST);

            JPanel body = new JPanel();
            body.setOpaque(false);
            body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
            JLabel message = text("<html><div style='width:" + width + "px'>" + esc(e.title) + "</div></html>");
            message.setName("toast.message");
            body.add(message);
            boolean more = e.details() != null;
            if (e.balloon() != null) {
                more &= !hasDetails(e.balloon());
                narrow(e.balloon(), Zoom.scale(440));
                e.balloon().setAlignmentX(LEFT_ALIGNMENT);
                body.add(e.balloon());
            } else if (!e.text.isEmpty()) {
                String shown = cut(e.text);
                more |= !shown.equals(e.text);
                JLabel details = text("<html><div style='width:" + width + "px'>" + esc(shown) + "</div></html>");
                details.setName("toast.details");
                if (e.action != null) {
                    link = details;
                    details.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                    details.addMouseListener(new MouseAdapter() {
                        @Override
                        public void mouseClicked(MouseEvent m) {
                            runAction();
                        }
                    });
                }
                body.add(details);
            }
            add(body, BorderLayout.CENTER);

            JButton close = new JButton(ActivityIcons.text("close", 16));
            close.setName("toast.close");
            close.setToolTipText("Close");
            close.getAccessibleContext().setAccessibleName("Close Notification");
            close.putClientProperty("JButton.buttonType", "toolBarButton");
            close.setFocusable(false);
            close.addActionListener(a -> dismiss());
            JPanel east = new JPanel(new BorderLayout());
            east.setOpaque(false);
            east.add(close, BorderLayout.NORTH);
            add(east, BorderLayout.EAST);

            if (more) {
                JButton details = new JButton("Show Details");
                details.setName("toast.showDetails");
                details.putClientProperty("FlatLaf.style", Colors.ACCENT_BUTTON); // the toast's one action, in blue
                details.addActionListener(a -> {
                    Toasts.close(this);
                    reveal(entry, this.frame);
                });
                JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
                buttons.setOpaque(false);
                buttons.add(details);
                add(buttons, BorderLayout.SOUTH);
            }
            setAlignmentX(RIGHT_ALIGNMENT);
            LookRefresh.with(this, this::colors);
        }

        /** NetBeans' panel of an exception has its own link to the details. */
        private static boolean hasDetails(java.awt.Component c) {
            String text = c instanceof javax.swing.AbstractButton ? ((javax.swing.AbstractButton) c).getText()
                    : c instanceof JLabel ? ((JLabel) c).getText() : null;
            if (text != null && text.replaceAll("<[^>]*>", "").trim().equalsIgnoreCase("Show Details")) {
                return true;
            }
            for (java.awt.Component child : c instanceof java.awt.Container ? ((java.awt.Container) c).getComponents() : new java.awt.Component[0]) {
                if (hasDetails(child)) {
                    return true;
                }
            }
            return false;
        }

        /** A long line in it (the message of an exception) ends with "..." instead of making the toast wide. */
        private static void narrow(java.awt.Component c, int width) {
            java.awt.Dimension d = c.getPreferredSize();
            if (c instanceof JLabel && ((JLabel) c).getClientProperty(javax.swing.plaf.basic.BasicHTML.propertyKey) == null && d.width > width) {
                c.setPreferredSize(new java.awt.Dimension(width, d.height));
                ((JLabel) c).setToolTipText(((JLabel) c).getText());
            }
            for (java.awt.Component child : c instanceof java.awt.Container ? ((java.awt.Container) c).getComponents() : new java.awt.Component[0]) {
                narrow(child, width);
            }
        }

        private JLabel text(String html) {
            JLabel l = new JLabel(html);
            l.setAlignmentX(LEFT_ALIGNMENT);
            texts.add(l);
            return l;
        }

        private void colors() {
            for (JLabel l : texts) {
                l.setForeground(l == link ? Colors.color("Component.linkColor", "#4DAAFC", "#0069CC")
                        : Colors.color("Label.foreground", "#CCCCCC", "#3B3B3B"));
            }
            repaint();
        }

        /** The details' action, as in NetBeans' balloon: runs and closes it. */
        void runAction() {
            Toasts.close(this);
            entry.markAsRead(true);
            entry.action.actionPerformed(new ActionEvent(this, ActionEvent.ACTION_PERFORMED, entry.text));
        }

        void dismiss() {
            Toasts.close(this);
            entry.markAsRead(true);
        }

        @Override
        public Dimension getMaximumSize() {
            return getPreferredSize();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int gap = Zoom.scale(6);
            int w = getWidth();
            int h = getHeight() - gap;
            int arc = Zoom.scale(8);
            boolean dark = Colors.isDark();
            for (int i = 1; i <= 4; i++) { // soft shadow, as VS Code's widget shadow; stronger on light ground
                g2.setColor(new Color(0, 0, 0, dark ? 28 : 22));
                g2.fillRoundRect(-i + 2, -i + 3, w + 2 * i - 4, h + 2 * i - 4, arc + i, arc + i);
            }
            java.awt.Shape card = new java.awt.geom.RoundRectangle2D.Float(0, 0, w - 1, h - 1, arc, arc);
            g2.setColor(background());
            g2.fill(card);
            // the severity at the left edge: red, yellow, else the accent
            java.awt.Shape clip = g2.getClip();
            g2.clip(card);
            g2.setColor(stripe(entry));
            g2.fillRect(0, 0, Zoom.scale(4), h);
            g2.setClip(clip);
            // a frame in the accent, as a focused button: the toast stands out from the panels behind it
            g2.setStroke(new java.awt.BasicStroke(Math.max(1f, Zoom.scale(1))));
            g2.setColor(Colors.color("Button.default.background", "#0078D4", "#005FB8"));
            g2.draw(card);
            g2.dispose();
        }
    }

    /** A shade above the popups in dark (the editor has their color), white in light. */
    static Color background() {
        if (!Colors.isDark()) {
            return Color.WHITE;
        }
        Color c = Colors.color("PopupMenu.background", "#1F1F1F", "#FFFFFF");
        int up = 14;
        return new Color(Math.min(255, c.getRed() + up), Math.min(255, c.getGreen() + up), Math.min(255, c.getBlue() + up));
    }

    /** The color of the severity: red for errors, yellow for warnings, else the accent. */
    static Color stripe(NotificationLog.Entry e) {
        if (Category.ERROR.equals(e.category)) {
            return Colors.color("vscodelook.toast.error", "#F14C4C", "#E51400");
        }
        if (Category.WARNING.equals(e.category)) {
            return Colors.color("vscodelook.toast.warning", "#CCA700", "#BF8803");
        }
        return Colors.color("Button.default.background", "#0078D4", "#005FB8");
    }

    /** VS Code's severity icons: error and warning by category; else the notification's icon, or info. */
    static Icon severity(NotificationLog.Entry e) {
        if (Category.ERROR.equals(e.category)) {
            return new Severity('x');
        }
        if (Category.WARNING.equals(e.category)) {
            return new Severity('!');
        }
        return e.icon != null ? e.icon : new Severity('i');
    }

    private static final class Severity implements Icon {
        private final char kind;

        Severity(char kind) {
            this.kind = kind;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            float s = getIconWidth();
            g2.translate(x, y);
            g2.scale(s / 16f, s / 16f);
            g2.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            switch (kind) {
                case 'x' -> {
                    g2.setColor(Colors.color("vscodelook.toast.error", "#F14C4C", "#E51400"));
                    g2.drawOval(1, 1, 14, 14);
                    g2.drawLine(5, 5, 11, 11);
                    g2.drawLine(11, 5, 5, 11);
                }
                case '!' -> {
                    g2.setColor(Colors.color("vscodelook.toast.warning", "#CCA700", "#BF8803"));
                    Path2D p = new Path2D.Float();
                    p.moveTo(8, 1.5);
                    p.lineTo(15, 14.5);
                    p.lineTo(1, 14.5);
                    p.closePath();
                    g2.draw(p);
                    g2.drawLine(8, 6, 8, 9);
                    g2.fillOval(7, 11, 2, 2);
                }
                default -> {
                    g2.setColor(Colors.color("vscodelook.toast.info", "#3794FF", "#1A85FF"));
                    g2.drawOval(1, 1, 14, 14);
                    g2.drawLine(8, 7, 8, 11);
                    g2.fillOval(7, 4, 2, 2);
                }
            }
            g2.dispose();
        }

        @Override
        public int getIconWidth() {
            return Zoom.scale(16);
        }

        @Override
        public int getIconHeight() {
            return Zoom.scale(16);
        }
    }
}
