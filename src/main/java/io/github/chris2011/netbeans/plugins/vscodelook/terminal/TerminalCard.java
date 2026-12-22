package io.github.chris2011.netbeans.plugins.vscodelook.terminal;

import io.github.chris2011.netbeans.plugins.vscodelook.common.HoverCard;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom;
import java.awt.Font;
import java.awt.Point;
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
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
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

    /** The terminal of the card shown. */
    private static TerminalSession of;

    private TerminalCard() {
    }

    /** The card for the terminal at a point of {@code target}; {@code at} gives it and the area of its name, or null. */
    static void attach(JComponent target, BiFunction<JComponent, Point, Object[]> at) {
        Point[] last = new Point[1];
        Timer open = new Timer(HoverCard.DELAY, e -> {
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
                } else if (HoverCard.shown() == null || of != hit[0]) {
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
        HoverCard.show(target, content(s), area);
        of = s;
    }

    public static void hide() {
        HoverCard.hide();
        of = null;
    }

    /** The card: name, PID, command line, shell integration, the two links. */
    public static JComponent content(TerminalSession s) {
        JPanel card = HoverCard.card("terminal.card");
        card.add(HoverCard.title("terminal.card.name", s.label()));
        card.add(HoverCard.line());
        card.add(HoverCard.text("terminal.card.pid", "Process ID (PID): " + (s.pid < 0 ? "–" : s.pid)));
        card.add(HoverCard.text("terminal.card.command", "Command line: " + s.commandLine()));
        card.add(HoverCard.line());
        card.add(HoverCard.text("terminal.card.integration", "Shell integration: " + (s.shellIntegration ? "Yes" : "No")));
        card.add(Box.createVerticalStrut(Zoom.scale(4)));
        card.add(HoverCard.links(HoverCard.link("terminal.card.environment", "Show Environment Contributions", () -> environment(s)),
                HoverCard.link("terminal.card.details", "Show Details", () -> details(s))));
        return card;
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
        return HoverCard.shown();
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
