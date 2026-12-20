package io.github.chris2011.netbeans.plugins.vscodelook.project;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.io.File;
import java.util.List;
import javax.swing.Action;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import org.openide.filesystems.FileUtil;

/**
 * VS Code's welcome page in a window without projects (Ctrl+Shift+Alt+N): Start (new project, open project), the
 * recent projects (a click opens one in this window) and the shortcuts of the empty editor.
 */
final class StartPage extends JPanel {

    private static final int RECENT = 10;
    private final JPanel recent = column();

    StartPage() {
        super(new GridBagLayout());
        setOpaque(false);
        JPanel page = column();
        JLabel title = new JLabel("Apache NetBeans");
        title.setFont(title.getFont().deriveFont(Font.PLAIN, title.getFont().getSize2D() * 2.4f));
        JLabel tagline = muted(new JLabel("Welcome"));
        tagline.setFont(tagline.getFont().deriveFont(tagline.getFont().getSize2D() * 1.4f));
        page.add(title);
        page.add(tagline);
        page.add(Box.createVerticalStrut(28));

        page.add(heading("Start"));
        page.add(link("New Project...", () -> run("Actions/Project/org-netbeans-modules-project-ui-NewProject.instance")));
        page.add(link("Open Project...", () -> run(
                "Actions/Project/io-github-chris2011-netbeans-plugins-vscodelook-OpenProjectAction.instance")));
        page.add(Box.createVerticalStrut(20));
        page.add(heading("Recent"));
        page.add(recent);
        page.add(Box.createVerticalStrut(28));
        JLabel hints = EmptyEditor.hints();
        hints.setAlignmentX(LEFT_ALIGNMENT);
        page.add(hints);
        add(page, new GridBagConstraints(0, 0, 1, 1, 1, 1, GridBagConstraints.CENTER, GridBagConstraints.NONE,
                new Insets(24, 24, 24, 24), 0, 0));
    }

    /** The recent projects are read whenever the page is shown: another window may have opened one meanwhile. */
    @Override
    public void addNotify() {
        super.addNotify();
        fillRecent(RecentList.entries());
    }

    void fillRecent(List<RecentList.Entry> projects) {
        recent.removeAll();
        if (projects.isEmpty()) {
            recent.add(muted(new JLabel("No recent projects")));
        }
        for (RecentList.Entry info : projects.subList(0, Math.min(RECENT, projects.size()))) {
            JPanel row = new JPanel();
            row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
            row.setOpaque(false);
            row.setAlignmentX(LEFT_ALIGNMENT);
            row.add(link(info.name, () -> OpenRecentProjectAction.open(info)));
            row.add(Box.createHorizontalStrut(12));
            File parent = info.dir.getParentFile();
            row.add(muted(new JLabel(parent == null ? info.dir.getPath() : parent.getPath())));
            recent.add(row);
        }
        recent.revalidate();
        recent.repaint();
    }

    /** Texts of the page (tests): headings, links, recent projects. */
    List<String> texts() {
        List<String> out = new java.util.ArrayList<>();
        collect(this, out);
        return out;
    }

    private static void collect(java.awt.Container c, List<String> out) {
        for (java.awt.Component each : c.getComponents()) {
            if (each instanceof JLabel && !((JLabel) each).getText().startsWith("<html>")) {
                out.add(((JLabel) each).getText());
            } else if (each instanceof JButton) {
                out.add(((JButton) each).getText());
            } else if (each instanceof java.awt.Container) {
                collect((java.awt.Container) each, out);
            }
        }
    }

    private static void run(String path) {
        Action a = FileUtil.getConfigObject(path, Action.class);
        if (a != null) {
            a.actionPerformed(new ActionEvent(StartPage.class, ActionEvent.ACTION_PERFORMED, ""));
        }
    }

    private static JPanel column() {
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setOpaque(false);
        p.setAlignmentX(LEFT_ALIGNMENT);
        return p;
    }

    private static JLabel heading(String text) {
        JLabel l = new JLabel(text);
        l.setFont(l.getFont().deriveFont(l.getFont().getSize2D() * 1.3f));
        l.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 6, 0));
        l.setAlignmentX(LEFT_ALIGNMENT);
        return l;
    }

    private static <T extends JComponent> T muted(T c) {
        io.github.chris2011.netbeans.plugins.vscodelook.theme.LookRefresh.with(c,
                () -> c.setForeground(Colors.color("descriptionForeground", "#9D9D9D", "#606060")));
        c.setAlignmentX(LEFT_ALIGNMENT);
        return c;
    }

    /** A link as in VS Code: accent text, no button look, hand cursor. */
    private static JButton link(String text, Runnable r) {
        JButton b = new JButton(text);
        Color c = Colors.color("Component.linkColor", "#4DAAFC", "#005FB8");
        b.setForeground(c);
        b.setContentAreaFilled(false);
        b.setBorderPainted(false);
        b.setFocusPainted(false);
        b.setBorder(javax.swing.BorderFactory.createEmptyBorder(3, 0, 3, 0));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setAlignmentX(LEFT_ALIGNMENT);
        b.addActionListener(e -> r.run());
        return b;
    }
}
