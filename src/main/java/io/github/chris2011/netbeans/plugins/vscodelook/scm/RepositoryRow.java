package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.ListCellRenderer;
import javax.swing.SwingUtilities;

/**
 * A repository as VS Code shows it: icon (checked when its changes are shown), name, at the right the branch ("*":
 * changes, "+": staged ones), synchronizing with the commits to pull and push or publishing the branch, a pull request
 * on GitHub for a branch that can have one ({@link PullRequest}), and "...". {@link #partAt} tells what is under the mouse.
 */
final class RepositoryRow extends JComponent implements ListCellRenderer<GitChanges.State> {

    enum Part { BRANCH, SYNC, PULL_REQUEST, MORE }

    private static final int ICON_SIZE = 16;
    private static final int GAP = 4;
    private static final int PAD = 5;

    /** A button of the row: what it does, where it is, icon and text. */
    private static final class Button {
        final Part part;
        final String icon;
        final String text;
        final Rectangle at = new Rectangle();

        Button(Part part, String icon, String text) {
            this.part = part;
            this.icon = icon;
            this.text = text;
        }
    }

    private GitChanges.State state;
    private boolean selected;
    /** Row and part under the mouse. */
    int hoverRow = -1;
    Part hover;
    private boolean hovered;

    RepositoryRow() {
        setOpaque(true);
    }

    @Override
    public Component getListCellRendererComponent(JList<? extends GitChanges.State> list, GitChanges.State s, int index,
            boolean isSelected, boolean focus) {
        state = s;
        selected = isSelected;
        hovered = index == hoverRow;
        setFont(list.getFont());
        setBackground(isSelected ? list.getSelectionBackground() : list.getBackground());
        setForeground(isSelected ? list.getSelectionForeground() : list.getForeground());
        return this;
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(120, Math.max(24, getFontMetrics(getFont()).getHeight() + 6));
    }

    static String branchText(GitChanges.State s) {
        return s.branch + (s.changes.isEmpty() ? "" : "*") + (s.staged.isEmpty() ? "" : "+");
    }

    /** "" without commits to pull or push, else "0\u2193 10\u2191". */
    static String syncText(GitChanges.State s) {
        return s.ahead + s.behind == 0 ? "" : s.behind + "\u2193 " + s.ahead + "\u2191";
    }

    private static List<Button> buttons(GitChanges.State s) {
        List<Button> out = new ArrayList<>();
        out.add(new Button(Part.BRANCH, "git", branchText(s)));
        if (s.upstream != null) {
            out.add(new Button(Part.SYNC, "sync", syncText(s)));
        } else if (s.tracking && !s.branch.isEmpty()) {
            out.add(new Button(Part.SYNC, "cloud-upload", ""));
        }
        if (s.pullRequest != null) {
            out.add(new Button(Part.PULL_REQUEST, "pull-request", ""));
        }
        out.add(new Button(Part.MORE, "more", ""));
        return out;
    }

    /** Places the buttons from the right; the branch gives way to the name when there is little room. */
    private static List<Button> layout(GitChanges.State s, FontMetrics fm, FontMetrics bold, int width, int height) {
        List<Button> all = buttons(s);
        int x = width - 4;
        for (int i = all.size() - 1; i >= 0; i--) {
            Button b = all.get(i);
            int w = icon() + 2 * GAP + (b.text.isEmpty() ? 0 : fm.stringWidth(b.text) + GAP);
            if (b.part == Part.BRANCH) {
                int name = PAD + icon() + PAD + bold.stringWidth(s.root.getName()) + 2 * GAP;
                w = Math.max(icon() + 2 * GAP, Math.min(w, x - Math.min(name, width * 3 / 5)));
            }
            x -= w;
            b.at.setBounds(x, 1, w, height - 2);
        }
        return all;
    }

    /** What is at {@code x} of a row; null: the row itself. */
    static Part partAt(GitChanges.State s, JList<?> list, int x, int width, int height) {
        for (Button b : layout(s, list.getFontMetrics(list.getFont()), list.getFontMetrics(list.getFont()), width, height)) {
            if (x >= b.at.x && x < b.at.x + b.at.width) {
                return b.part;
            }
        }
        return null;
    }

    static Rectangle boundsOf(Part part, GitChanges.State s, JList<?> list, int width, int height) {
        for (Button b : layout(s, list.getFontMetrics(list.getFont()), list.getFontMetrics(list.getFont()), width, height)) {
            if (b.part == part) {
                return b.at;
            }
        }
        return null;
    }

    static String tooltip(Part part, GitChanges.State s) {
        if (part == null) {
            return s.root.getPath() + (s.note == null ? "" : " \u2013 " + s.note);
        }
        switch (part) {
            case BRANCH:
                return s.branch + " \u2013 Checkout Branch...";
            case SYNC:
                return s.upstream == null ? "Publish Branch"
                        : "Synchronize Changes: pull " + s.behind + " and push " + s.ahead + " commits, " + s.upstream;
            case PULL_REQUEST:
                return "Create Pull Request on GitHub: " + s.pullRequest;
            default:
                return "More Actions...";
        }
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        try {
            Object hints = java.awt.Toolkit.getDefaultToolkit().getDesktopProperty("awt.font.desktophints");
            if (hints instanceof java.util.Map) {
                g.addRenderingHints((java.util.Map<?, ?>) hints);
            }
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(getBackground());
            g.fillRect(0, 0, getWidth(), getHeight());
            FontMetrics fm = getFontMetrics(getFont());
            int base = (getHeight() - fm.getHeight()) / 2 + fm.getAscent();
            int iconY = (getHeight() - icon()) / 2;
            g.setFont(getFont());
            g.setColor(getForeground());
            icon(selected ? "repo-selected" : "repo").paintIcon(this, g, PAD, iconY);
            List<Button> buttons = layout(state, fm, fm, getWidth(), getHeight());
            int name = PAD + icon() + PAD;
            g.drawString(SwingUtilities.layoutCompoundLabel(this, fm, state.root.getName(), null, 0, 2, 0, 2,
                    new Rectangle(0, 0, Math.max(0, buttons.get(0).at.x - name - GAP), getHeight()), new Rectangle(), new Rectangle(), 0),
                    name, base);
            for (Button b : buttons) {
                if (hovered && b.part == hover) {
                    g.setColor(new Color(128, 128, 128, 60));
                    g.fillRoundRect(b.at.x, b.at.y, b.at.width, b.at.height, 6, 6);
                }
                g.setColor(getForeground());
                icon(b.icon).paintIcon(this, g, b.at.x + GAP, iconY);
                if (!b.text.isEmpty()) {
                    int room = b.at.width - icon() - 2 * GAP;
                    g.drawString(SwingUtilities.layoutCompoundLabel(this, fm, b.text, null, 0, 2, 0, 2,
                            new Rectangle(0, 0, Math.max(0, room), getHeight()), new Rectangle(), new Rectangle(), 0),
                            b.at.x + GAP + icon() + 2, base);
                }
            }
        } finally {
            g.dispose();
        }
    }

    private static Icon icon(String name) {
        return ActivityIcons.get(name, ICON_SIZE);
    }

    private static int icon() {
        return io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom.scale(ICON_SIZE);
    }

    // painted only, like every renderer
    @Override
    public void repaint(long tm, int x, int y, int width, int height) {
    }

    @Override
    public void revalidate() {
    }
}
