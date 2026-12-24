package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JTree;
import javax.swing.ToolTipManager;
import javax.swing.UIManager;
import javax.swing.plaf.basic.BasicGraphicsUtils;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreeModel;
import javax.swing.tree.TreePath;

/**
 * The tree of {@link ChangeTree} with the right side of its rows as in VS Code: the letter of a file, a dot in the
 * color of what changed in a folder, the number of files of a group, and left of it the actions of the row under the
 * mouse. A cell renderer cannot paint them: it is as wide as its text.
 */
final class ChangeRows extends JTree {

    enum Action {
        OPEN_FILE("file-open", "Open File"), DISCARD("discard", "Discard Changes"), STAGE("add", "Stage Changes"),
        UNSTAGE("minimize", "Unstage Changes");

        final String icon;
        final String text;

        Action(String icon, String text) {
            this.icon = icon;
            this.text = text;
        }
    }

    private static final int ICON = 16;
    /** Letters, the one that gives a folder its color first. */
    private static final String RANK = "CMAUD";
    private int hoverRow = -1;
    private Action hover;

    ChangeRows(TreeModel model) {
        super(model);
        setOpaque(false); // the row under the mouse is painted behind the text
        ToolTipManager.sharedInstance().registerComponent(this);
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        return true; // the right side is at the edge of what is seen
    }

    /** What the row of {@code node} offers, from the left. */
    static List<Action> actions(DefaultMutableTreeNode node) {
        List<Action> out = new ArrayList<>();
        Object o = node.getUserObject();
        if (o instanceof GitChanges.Entry && ((GitChanges.Entry) o).letter != 'D') {
            out.add(Action.OPEN_FILE);
        }
        if (ChangeTree.groupOf(node).staged) {
            out.add(Action.UNSTAGE);
        } else if (o instanceof GitChanges.Entry || node.getChildCount() > 0) {
            out.add(Action.DISCARD);
            out.add(Action.STAGE);
        }
        return out;
    }

    /** The letter whose color a folder with these files gets. */
    static char status(List<GitChanges.Entry> entries) {
        char best = 'D';
        for (GitChanges.Entry e : entries) {
            best = RANK.indexOf(e.letter) < RANK.indexOf(best) ? e.letter : best;
        }
        return best;
    }

    private DefaultMutableTreeNode node(int row) {
        TreePath path = getPathForRow(row);
        return path == null ? null : (DefaultMutableTreeNode) path.getLastPathComponent();
    }

    private int rowAt(Point p) {
        int row = getClosestRowForLocation(p.x, p.y);
        Rectangle r = getRowBounds(row);
        return r != null && p.y >= r.y && p.y < r.y + r.height ? row : -1;
    }

    DefaultMutableTreeNode nodeAt(Point p) {
        return node(rowAt(p));
    }

    /** The action at {@code p}, or null. */
    Action actionAt(Point p) {
        int row = rowAt(p);
        List<Action> all = row < 0 ? List.of() : actions(node(row));
        for (int i = 0; i < all.size(); i++) {
            if (bounds(row, i).contains(p)) {
                return all.get(i);
            }
        }
        return null;
    }

    /** Where the action {@code i} of a row is. */
    Rectangle bounds(int row, int i) {
        Rectangle r = getRowBounds(row);
        return new Rectangle(left(row, i), r.y, Zoom.scale(ICON + 6), r.height);
    }

    private int left(int row, int i) {
        return getWidth() - statusWidth(row) - (actions(node(row)).size() - i) * Zoom.scale(ICON + 6);
    }

    /** Where letter, dot or number of a row are, up to the right edge. */
    private Rectangle status(int row) {
        Rectangle r = getRowBounds(row);
        int w = statusWidth(row);
        return new Rectangle(getWidth() - w, r.y, w, r.height);
    }

    private int statusWidth(int row) {
        Object o = node(row).getUserObject();
        int w = Zoom.scale(ICON);
        if (o instanceof ChangeTree.Group) {
            w = Math.max(w, getFontMetrics(getFont()).stringWidth(count(o)) + Zoom.scale(10));
        }
        return w + Zoom.scale(8);
    }

    private static String count(Object group) {
        return String.valueOf(((ChangeTree.Group) group).entries.size());
    }

    /** Where the text of a row ends at the latest. For the renderer: the bounds of a row would ask it again. */
    int room(int row) {
        if (node(row) == null) {
            return Integer.MAX_VALUE;
        }
        return (row == hoverRow ? left(row, 0) : getWidth() - statusWidth(row)) - Zoom.scale(4);
    }

    @Override
    protected void processMouseEvent(MouseEvent e) {
        hover(e.getID() == MouseEvent.MOUSE_EXITED ? null : e.getPoint());
        super.processMouseEvent(e);
    }

    @Override
    protected void processMouseMotionEvent(MouseEvent e) {
        hover(e.getPoint());
        super.processMouseMotionEvent(e);
    }

    private void hover(Point p) {
        int row = p == null ? -1 : rowAt(p);
        Action action = row < 0 ? null : actionAt(p);
        if (row != hoverRow || action != hover) {
            hoverRow = row;
            hover = action;
            repaint();
        }
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        int row = rowAt(e.getPoint());
        Action action = row < 0 ? null : actionAt(e.getPoint());
        Object o = row < 0 ? null : node(row).getUserObject();
        return action != null ? action.text : o instanceof GitChanges.Entry ? ((GitChanges.Entry) o).path : null;
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        try {
            Rectangle clip = g.getClipBounds();
            g.setColor(getBackground());
            g.fillRect(clip.x, clip.y, clip.width, clip.height);
            Rectangle over = hoverRow < 0 || isRowSelected(hoverRow) ? null : getRowBounds(hoverRow);
            if (over != null) {
                g.setColor(Colors.color("VSCodeLook.list.hoverBackground", "#2A2D2E", "#F2F2F2"));
                g.fillRect(0, over.y, getWidth(), over.height);
            }
            super.paintComponent(g0);
            g.setFont(getFont());
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int last = getClosestRowForLocation(0, clip.y + clip.height);
            for (int row = Math.max(0, getClosestRowForLocation(0, clip.y)); row <= last; row++) {
                paintStatus(g, row);
                if (row == hoverRow) {
                    paintActions(g, row);
                }
            }
        } finally {
            g.dispose();
        }
    }

    private void paintStatus(Graphics2D g, int row) {
        DefaultMutableTreeNode node = node(row);
        Object o = node.getUserObject();
        Rectangle at = status(row);
        int width = at.width - Zoom.scale(8);
        if (o instanceof ChangeTree.Group) {
            int h = Math.min(at.height, getFontMetrics(getFont()).getHeight() + 2);
            g.setColor(Colors.color("VSCodeLook.badge.background", "#616161", "#CCCCCC"));
            g.fillRoundRect(at.x, at.y + (at.height - h) / 2, width, h, h, h);
            g.setColor(Colors.color("VSCodeLook.badge.foreground", "#F8F8F8", "#3B3B3B"));
            text(g, count(o), at, width);
            return;
        }
        boolean file = o instanceof GitChanges.Entry;
        char letter = file ? ((GitChanges.Entry) o).letter : status(ChangeTree.entriesBelow(node));
        g.setColor(isRowSelected(row) && isFocusOwner() ? UIManager.getColor("Tree.selectionForeground") : ScmView.color(letter));
        if (file) {
            text(g, String.valueOf(letter), at, width);
        } else {
            int d = Zoom.scale(6);
            g.fillOval(at.x + (width - d) / 2, at.y + (at.height - d) / 2, d, d);
        }
    }

    private void text(Graphics2D g, String text, Rectangle at, int width) {
        FontMetrics fm = getFontMetrics(getFont());
        BasicGraphicsUtils.drawString(this, g, text, at.x + (width - fm.stringWidth(text)) / 2f,
                at.y + (at.height - fm.getHeight()) / 2 + fm.getAscent());
    }

    private void paintActions(Graphics2D g, int row) {
        List<Action> all = actions(node(row));
        Color text = isRowSelected(row) && isFocusOwner() ? UIManager.getColor("Tree.selectionForeground") : getForeground();
        for (int i = 0; i < all.size(); i++) {
            Rectangle at = bounds(row, i);
            if (all.get(i) == hover) {
                g.setColor(new Color(128, 128, 128, 60));
                g.fillRoundRect(at.x, at.y + 1, at.width, at.height - 2, 6, 6);
            }
            g.setColor(text);
            ActivityIcons.get(all.get(i).icon, ICON).paintIcon(this, g, at.x + (at.width - Zoom.scale(ICON)) / 2,
                    at.y + (at.height - Zoom.scale(ICON)) / 2);
        }
    }
}
