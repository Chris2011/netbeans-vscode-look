package io.github.chris2011.netbeans.plugins.vscodelook.common;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.UIManager;
import javax.swing.plaf.basic.BasicGraphicsUtils;

/**
 * One line of text in parts (color, bold, marked), for the cells of lists and trees. A JLabel with HTML lays out a
 * document for every row it paints or measures; this draws the parts. Text that does not fit ends with "...".
 */
public final class StyledText extends JComponent {

    private static final class Part {
        final String text;
        final Color color;
        final Color mark;
        final boolean bold;

        Part(String text, Color color, Color mark, boolean bold) {
            this.text = text;
            this.color = color;
            this.mark = mark;
            this.bold = bold;
        }
    }

    private final List<Part> parts = new ArrayList<>();
    private Part end;
    private Icon icon;
    private int iconGap = 4;
    private int until = Integer.MAX_VALUE;
    private static final int END_GAP = 8;
    private Font boldOf;
    private Font bold;

    /** Text smoothed as in every label: Swing hands these hints only to components with a UI. */
    public StyledText() {
        for (Object hint : List.of(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.KEY_TEXT_LCD_CONTRAST)) {
            putClientProperty(hint, UIManager.get(hint));
        }
    }

    /** Starts a new line. */
    public StyledText clear(Icon newIcon) {
        parts.clear();
        end = null;
        icon = newIcon;
        return this;
    }

    /** {@code color} null: the foreground. */
    public StyledText add(String text, Color color, boolean isBold) {
        if (!text.isEmpty()) {
            parts.add(new Part(text, color, null, isBold));
        }
        return this;
    }

    /** Text on a colored background (a search hit). */
    public StyledText mark(String text, Color background) {
        parts.add(new Part(text, null, background, false));
        return this;
    }

    /** Text at the right edge of the cell. */
    public StyledText end(String text, Color color) {
        end = text.isEmpty() ? null : new Part(text, color, null, false);
        return this;
    }

    /** The characters at {@code positions} (ascending, may be null) bold in {@code color}, the others normal. */
    public StyledText addMatched(String text, int[] positions, Color color) {
        int from = 0;
        for (int i = 0; positions != null && i < positions.length;) {
            int start = positions[i];
            int end = start + 1;
            for (i++; i < positions.length && positions[i] == end; i++) {
                end++;
            }
            if (start < from || end > text.length()) {
                break;
            }
            add(text.substring(from, start), null, false);
            add(text.substring(start, end), color, true);
            from = end;
        }
        return add(text.substring(from), null, false);
    }

    /** Room up to {@code x} in the list or tree: what is painted there stays free. */
    public StyledText until(int x) {
        until = x;
        return this;
    }

    public void setIconGap(int gap) {
        iconGap = gap;
    }

    /** The whole text (tests, E2E). */
    public String getText() {
        StringBuilder sb = new StringBuilder();
        parts.forEach(p -> sb.append(p.text));
        return sb.toString();
    }

    private Font font(Part p) {
        Font f = getFont();
        if (!p.bold) {
            return f;
        }
        if (boldOf != f) {
            boldOf = f;
            bold = f.deriveFont(Font.BOLD);
        }
        return bold;
    }

    @Override
    public Dimension getPreferredSize() {
        if (getFont() == null) {
            return new Dimension();
        }
        int w = icon == null ? 0 : icon.getIconWidth() + iconGap;
        for (Part p : parts) {
            w += getFontMetrics(font(p)).stringWidth(p.text);
        }
        if (end != null) {
            w += getFontMetrics(getFont()).stringWidth(end.text) + END_GAP;
        }
        int h = Math.max(getFontMetrics(getFont()).getHeight(), icon == null ? 0 : icon.getIconHeight());
        Insets in = getInsets();
        return new Dimension(w + in.left + in.right, h + in.top + in.bottom);
    }

    @Override
    public Dimension getMinimumSize() {
        return new Dimension(0, getPreferredSize().height);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g;
        if (isOpaque()) {
            g2.setColor(getBackground());
            g2.fillRect(0, 0, getWidth(), getHeight());
        }
        Insets in = getInsets();
        int x = in.left;
        int right = Math.min(getWidth() - in.right, until - getX());
        int height = getHeight() - in.top - in.bottom;
        if (icon != null) {
            icon.paintIcon(this, g2, x, in.top + (height - icon.getIconHeight()) / 2);
            x += icon.getIconWidth() + iconGap;
        }
        FontMetrics normal = getFontMetrics(getFont());
        int baseline = in.top + (height - normal.getHeight()) / 2 + normal.getAscent();
        if (end != null) {
            int w = normal.stringWidth(end.text);
            g2.setColor(end.color != null ? end.color : getForeground());
            g2.setFont(getFont());
            BasicGraphicsUtils.drawString(this, g2, end.text, right - w, baseline);
            right -= w + END_GAP;
        }
        Rectangle clip = g2.getClipBounds();
        for (int i = 0; i < parts.size() && x < right && (clip == null || x < clip.x + clip.width); i++) {
            Part p = parts.get(i);
            Font f = font(p);
            FontMetrics fm = getFontMetrics(f);
            int w = fm.stringWidth(p.text);
            String text = p.text;
            if (x + w > right) {
                text = BasicGraphicsUtils.getClippedString(this, fm, text, right - x);
                w = right - x;
            }
            if (p.mark != null) {
                g2.setColor(p.mark);
                g2.fillRect(x, baseline - normal.getAscent(), w, normal.getHeight());
            }
            g2.setColor(p.color != null ? p.color : getForeground());
            g2.setFont(f);
            BasicGraphicsUtils.drawString(this, g2, text, x, baseline);
            x += w;
        }
    }

    // A cell is no part of the window: as DefaultTreeCellRenderer, it tells nobody about its changes.

    @Override
    public void invalidate() {
    }

    @Override
    public void revalidate() {
    }

    @Override
    public void repaint() {
    }

    @Override
    public void repaint(long tm, int x, int y, int width, int height) {
    }

    @Override
    public void repaint(Rectangle r) {
    }
}
