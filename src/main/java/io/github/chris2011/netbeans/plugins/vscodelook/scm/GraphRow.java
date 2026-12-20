package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.ListCellRenderer;
import javax.swing.SwingUtilities;

/**
 * A row of the graph: the lanes with the commit on its own, subject and author, at the right the branches and tags that
 * are there. An opened commit has a row for each file below it, through which its lanes go on.
 */
final class GraphRow extends JComponent implements ListCellRenderer<GraphRow.Item> {

    /** A commit, or ({@code file}) a file of the commit above. */
    static final class Item {
        final GitGraph.Row row;
        final GitChanges.Entry file;

        Item(GitGraph.Row row, GitChanges.Entry file) {
            this.row = row;
            this.file = file;
        }
    }

    private static final int LANE = 12;
    private static final int DOT = 4;
    private static final int ICON_SIZE = 12;
    /** More lanes than this are not drawn: the text needs its room. */
    private static final int MAX_LANES = 14;
    private static final Color[] PALETTE = {new Color(0x3B8EEA), new Color(0xB180D7), new Color(0xE2803A), new Color(0x40B0A6),
        new Color(0xDC6A97), new Color(0xC7A52B), new Color(0x7FA650)};

    private Item item;
    private boolean selected;

    GraphRow() {
        setOpaque(true);
    }

    @Override
    public Component getListCellRendererComponent(JList<? extends Item> list, Item value, int index, boolean isSelected,
            boolean focus) {
        item = value;
        selected = isSelected;
        setFont(list.getFont());
        setBackground(isSelected ? list.getSelectionBackground() : list.getBackground());
        setForeground(isSelected ? list.getSelectionForeground() : list.getForeground());
        return this;
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(120, Math.max(22, getFontMetrics(getFont()).getHeight() + 4));
    }

    private static Color color(int lane) {
        return PALETTE[lane % PALETTE.length];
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
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setColor(getBackground());
            g.fillRect(0, 0, getWidth(), getHeight());
            GitGraph.Row r = item.row;
            int x = LANE * (Math.min(MAX_LANES, item.file == null ? r.width() : r.below.size()) + 1);
            if (item.file == null) {
                lanes(g, r);
                commit(g, r.commit, x);
            } else {
                for (int i = 0; i < r.below.size(); i++) {
                    line(g, r.below.get(i).color, i, 0, i, getHeight());
                }
                file(g, x + LANE);
            }
        } finally {
            g.dispose();
        }
    }

    private static double at(int lane) {
        return LANE * lane + LANE / 2.0 + 2;
    }

    private static void line(Graphics2D g, int color, int from, double y1, int to, double y2) {
        if (from >= MAX_LANES || to >= MAX_LANES) {
            return;
        }
        g.setColor(color(color));
        g.setStroke(new BasicStroke(1.6f));
        Path2D p = new Path2D.Double();
        p.moveTo(at(from), y1);
        double middle = (y1 + y2) / 2;
        p.curveTo(at(from), middle, at(to), middle, at(to), y2);
        g.draw(p);
    }

    private static Ellipse2D circle(double x, double y, double radius) {
        return new Ellipse2D.Double(x - radius, y - radius, 2 * radius, 2 * radius);
    }

    private void lanes(Graphics2D g, GitGraph.Row r) {
        double middle = getHeight() / 2.0;
        for (int i = 0; i < r.above.size(); i++) {
            if (r.next[i] < 0) {
                line(g, r.above.get(i).color, i, 0, r.lane, middle);
            } else {
                line(g, r.above.get(i).color, i, 0, r.next[i], getHeight());
            }
        }
        for (int to : r.starts) {
            line(g, r.below.get(to).color, r.lane, middle, to, getHeight());
        }
        if (r.lane >= MAX_LANES) {
            return;
        }
        double x = at(r.lane);
        boolean change = r.commit.kind != GitGraph.Kind.COMMIT;
        if (!change && !r.commit.head && r.commit.parents.size() < 2) {
            g.setColor(color(r.color));
            g.fill(circle(x, middle, DOT));
            return;
        }
        g.setColor(getBackground()); // a ring; merges have a dot in it
        g.fill(circle(x, middle, DOT + 1.2));
        g.setColor(color(r.color));
        g.setStroke(change ? new BasicStroke(1.4f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1, new float[] {2.2f, 1.8f}, 0)
                : new BasicStroke(2f));
        g.draw(circle(x, middle, DOT + 1.2));
        if (!change && !r.commit.head) {
            g.fill(circle(x, middle, 2));
        }
    }

    private void commit(Graphics2D g, GitGraph.Commit c, int x) {
        int right = labels(g, c, x);
        Font font = c.head ? getFont().deriveFont(Font.BOLD) : getFont();
        FontMetrics fm = getFontMetrics(font);
        int base = (getHeight() - fm.getHeight()) / 2 + fm.getAscent();
        g.setFont(font);
        g.setColor(getForeground());
        String subject = clip(fm, c.subject, right - x);
        g.drawString(subject, x, base);
        int author = x + fm.stringWidth(subject) + 8;
        if (subject.equals(c.subject) && author < right - 20) {
            g.setFont(getFont());
            g.setColor(quiet());
            g.drawString(clip(getFontMetrics(getFont()), c.author, right - author), author, base);
        }
    }

    private Color quiet() {
        return selected ? getForeground() : Colors.color("Label.disabledForeground", "#8C8C8C", "#767676");
    }

    private static String clip(FontMetrics fm, String s, int width) {
        return SwingUtilities.layoutCompoundLabel(null, fm, s, null, 0, 2, 0, 2, new Rectangle(0, 0, Math.max(0, width), 100),
                new Rectangle(), new Rectangle(), 0);
    }

    /** Branches and tags, at most half of the row: the first with its name, others as an icon where it is narrow. */
    private int labels(Graphics2D g, GitGraph.Commit c, int from) {
        List<String> refs = new ArrayList<>(c.refs);
        refs.sort(java.util.Comparator.comparingInt(GraphRow::rank));
        FontMetrics fm = getFontMetrics(getFont());
        int room = (getWidth() - from) / 2;
        List<String> names = new ArrayList<>();
        int used = 0;
        for (int i = 0; i < refs.size(); i++) {
            String name = i == 0 || room - used > 140 ? clip(fm, GitLog.shortName(refs.get(i)), Math.min(150, room - used - 30)) : "";
            int w = width(fm, name);
            if (i > 0 && used + w > room) {
                break;
            }
            names.add(name);
            used += w;
        }
        int start = getWidth() - 4 - used;
        int x = start;
        int h = Math.min(getHeight() - 2, fm.getHeight() + 1);
        for (int i = 0; i < names.size(); i++) {
            String ref = refs.get(i);
            int w = width(fm, names.get(i));
            g.setColor(rank(ref) == 0 ? color(GitGraph.LOCAL) : rank(ref) == 1 ? color(GitGraph.REMOTE) : new Color(0x6C7A89));
            g.fillRoundRect(x, (getHeight() - h) / 2, w - 3, h, 8, 8);
            g.setColor(Color.WHITE);
            ActivityIcons.get(rank(ref) == 0 ? "target" : rank(ref) == 1 ? "cloud" : "tag", ICON_SIZE)
                    .paintIcon(this, g, x + 4, (getHeight() - icon()) / 2);
            g.setFont(getFont());
            g.drawString(names.get(i), x + icon() + 7, (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
            x += w;
        }
        return names.isEmpty() ? getWidth() - 4 : start - 6;
    }

    private static int width(FontMetrics fm, String name) {
        return icon() + 11 + (name.isEmpty() ? 0 : fm.stringWidth(name) + 5);
    }

    private static int rank(String ref) {
        return ref.startsWith("refs/heads/") ? 0 : ref.startsWith("refs/remotes/") ? 1 : 2;
    }

    private void file(Graphics2D g, int x) {
        GitChanges.Entry f = item.file;
        FontMetrics fm = getFontMetrics(getFont());
        int base = (getHeight() - fm.getHeight()) / 2 + fm.getAscent();
        g.setFont(getFont());
        g.setColor(selected ? getForeground() : ScmView.color(f.letter));
        int letter = getWidth() - 10 - fm.charWidth('M');
        g.drawString(String.valueOf(f.letter), letter, base);
        String name = clip(fm, f.file.getName(), letter - x - 6);
        g.drawString(name, x, base);
        int folder = x + fm.stringWidth(name) + 8;
        int slash = f.path.lastIndexOf('/');
        if (slash > 0 && folder < letter - 20) {
            g.setColor(quiet());
            g.drawString(clip(fm, f.path.substring(0, slash), letter - folder - 6), folder, base);
        }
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
