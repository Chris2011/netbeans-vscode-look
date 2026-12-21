package io.github.chris2011.netbeans.plugins.vscodelook.terminal;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.MouseInfo;
import java.awt.Point;
import java.awt.PointerInfo;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.Popup;
import javax.swing.PopupFactory;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import org.openide.DialogDescriptor;
import org.openide.DialogDisplayer;

/**
 * The card of a terminal under the mouse, like VS Code's (SPEC.md 2z): name, process ID, command line and shell
 * integration, with Show Environment Contributions (what the terminal adds to the shell's environment) and Show Details
 * (all of it, with what runs in the shell). It shows after a moment over the terminal's name and goes when the mouse
 * leaves both.
 */
public final class TerminalCard {

    private static final int DELAY = 500;
    private static Popup popup;
    /** The card shown, its terminal and the component it belongs to. */
    static JComponent card;
    private static TerminalSession of;
    private static Component owner;
    private static final Timer WATCH = new Timer(200, e -> hideWhenAway());

    private TerminalCard() {
    }

    /** The card for the terminal at a point of {@code target}; {@code at} gives it and the area of its name, or null. */
    static void attach(JComponent target, BiFunction<JComponent, Point, Object[]> at) {
        Point[] last = new Point[1];
        Timer open = new Timer(DELAY, e -> {
            Object[] hit = last[0] == null ? null : at.apply(target, last[0]);
            if (hit != null && target.isShowing()) {
                show(target, (TerminalSession) hit[0], (Rectangle) hit[1]);
            }
        });
        open.setRepeats(false);
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                last[0] = e.getPoint();
                Object[] hit = at.apply(target, e.getPoint());
                if (hit == null) {
                    open.stop();
                } else if (popup == null || of != hit[0]) {
                    open.restart();
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                open.stop();
            }

            @Override
            public void mousePressed(MouseEvent e) {
                open.stop();
                hide();
            }
        };
        target.addMouseListener(mouse);
        target.addMouseMotionListener(mouse);
    }

    /** Shows the card below {@code area} (in {@code target}). */
    public static void show(JComponent target, TerminalSession s, Rectangle area) {
        hide();
        card = content(s);
        Point p = new Point(area.x, area.y + area.height + Zoom.scale(2));
        SwingUtilities.convertPointToScreen(p, target);
        popup = PopupFactory.getSharedInstance().getPopup(target, card, p.x, p.y);
        popup.show();
        of = s;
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
        of = null;
        owner = null;
    }

    /** Gone when the mouse is over neither the card nor the name. */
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

    /** The card: name, PID, command line, shell integration, the two links. */
    public static JComponent content(TerminalSession s) {
        JPanel card = new JPanel();
        card.setName("terminal.card");
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBackground(Colors.color("PopupMenu.background", "#1F1F1F", "#FFFFFF"));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Colors.color("PopupMenu.borderColor", "#454545", "#C8C8C8")),
                BorderFactory.createEmptyBorder(Zoom.scale(6), Zoom.scale(8), Zoom.scale(6), Zoom.scale(8))));
        JLabel name = text("terminal.card.name", s.label());
        name.setFont(name.getFont().deriveFont(Font.BOLD));
        card.add(name);
        card.add(line());
        card.add(text("terminal.card.pid", "Process ID (PID): " + (s.pid < 0 ? "–" : s.pid)));
        card.add(text("terminal.card.command", "Command line: " + s.commandLine()));
        card.add(line());
        card.add(text("terminal.card.integration", "Shell integration: " + (s.shellIntegration ? "Yes" : "No")));
        JPanel links = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        links.setOpaque(false);
        links.setAlignmentX(Component.LEFT_ALIGNMENT);
        links.add(link("terminal.card.environment", "Show Environment Contributions", () -> environment(s)));
        links.add(Box.createHorizontalStrut(Zoom.scale(16)));
        links.add(link("terminal.card.details", "Show Details", () -> details(s)));
        card.add(Box.createVerticalStrut(Zoom.scale(4)));
        card.add(links);
        return card;
    }

    private static JLabel text(String name, String text) {
        JLabel l = new JLabel(text);
        l.setName(name);
        l.setForeground(Colors.color("Label.foreground", "#CCCCCC", "#3B3B3B"));
        l.setBorder(BorderFactory.createEmptyBorder(Zoom.scale(2), 0, Zoom.scale(2), 0));
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }

    /** A line across the card, with room above and below. */
    private static JComponent line() {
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

    private static JLabel link(String name, String text, Runnable r) {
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

    /** "TERM=xterm-256color" per line: what the terminal adds to the shell's environment. */
    public static String environmentText(TerminalSession s) {
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, String> e : s.contributions.entrySet()) {
            out.append(e.getKey()).append('=').append(e.getValue()).append('\n');
        }
        return out.toString();
    }

    public static String detailsText(TerminalSession s) {
        StringBuilder out = new StringBuilder();
        out.append("Name: ").append(s.label()).append('\n');
        out.append("Process ID (PID): ").append(s.pid < 0 ? "–" : String.valueOf(s.pid)).append('\n');
        out.append("Command line: ").append(s.commandLine()).append('\n');
        out.append("Working directory: ").append(s.cwd == null ? "" : s.cwd.getAbsolutePath()).append('\n');
        out.append("Started: ").append(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
                .format(s.started.atZone(ZoneId.systemDefault()))).append('\n');
        out.append("Shell integration: ").append(s.shellIntegration ? "Yes" : "No").append('\n');
        List<String> running;
        try {
            running = s.processes.get();
        } catch (RuntimeException e) { // the system does not tell, or the process is gone
            running = List.of();
        }
        out.append("\nProcesses (PID, program):\n");
        for (String p : running) {
            out.append("  ").append(p).append('\n');
        }
        out.append("\nEnvironment contributions:\n");
        for (String line : environmentText(s).split("\n")) {
            if (!line.isEmpty()) {
                out.append("  ").append(line).append('\n');
            }
        }
        return out.toString();
    }

    /** Shown last (tests, E2E). */
    static java.awt.Dialog dialog;

    public static java.awt.Dialog lastDialog() {
        return dialog;
    }

    /** The card shown, or null (tests, E2E). */
    public static JComponent shown() {
        return card;
    }

    private static void environment(TerminalSession s) {
        window("Environment Contributions: " + s.label(), "The terminal adds these to the environment of the shell:\n\n"
                + environmentText(s));
    }

    private static void details(TerminalSession s) {
        window("Terminal: " + s.label(), detailsText(s));
    }

    /** Text to read and copy; not modal. */
    private static void window(String title, String text) {
        JTextArea area = new JTextArea(text);
        area.setName("terminal.card.text");
        area.setEditable(false);
        area.setCaretPosition(0);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, area.getFont().getSize()));
        area.setBorder(BorderFactory.createEmptyBorder(Zoom.scale(6), Zoom.scale(8), Zoom.scale(6), Zoom.scale(8)));
        JScrollPane scroll = new JScrollPane(area);
        scroll.setPreferredSize(new java.awt.Dimension(Zoom.scale(560), Zoom.scale(260)));
        DialogDescriptor d = new DialogDescriptor(scroll, title, false, new Object[] {DialogDescriptor.OK_OPTION},
                DialogDescriptor.OK_OPTION, DialogDescriptor.DEFAULT_ALIGN, null, null);
        dialog = DialogDisplayer.getDefault().createDialog(d);
        dialog.setVisible(true);
    }
}
