package io.github.chris2011.netbeans.plugins.vscodelook.palette;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import java.awt.Dimension;
import javax.swing.JComponent;
import javax.swing.UIManager;
import static io.github.chris2011.netbeans.plugins.vscodelook.palette.Palette.*;
/** Switch for two states, segmented control for more, VS Code style. */
public final class ToggleView extends JComponent {
    private PaletteItem.Toggle toggle;
    private boolean selected;

    void set(PaletteItem.Toggle toggle, boolean selected) {
        this.toggle = toggle;
        this.selected = selected;
    }

    @Override
    public Dimension getPreferredSize() {
        if (toggle == null || toggle.states.size() == 2) {
            return new Dimension(36, 18);
        }
        java.awt.FontMetrics fm = getFontMetrics(font());
        int w = 0;
        for (String s : toggle.states) {
            w += fm.stringWidth(s) + 14;
        }
        return new Dimension(w, 18);
    }

    /** The segments' font: one size smaller than labels. Size and clicks are measured with it too. */
    private static java.awt.Font font() {
        java.awt.Font f = UIManager.getFont("Label.font");
        return f.deriveFont(f.getSize2D() - 1f);
    }

    /** The state at {@code x} (in this view): the clicked segment, the other state of a switch; -1 beside it. */
    int stateAt(int x) {
        if (toggle == null) {
            return -1;
        }
        if (toggle.states.size() == 2) {
            return x >= getWidth() - 32 ? 1 - toggle.current.getAsInt() : -1;
        }
        java.awt.FontMetrics fm = getFontMetrics(font());
        int left = getWidth() - getPreferredSize().width;
        for (int i = 0; i < toggle.states.size(); i++) {
            int w = fm.stringWidth(toggle.states.get(i)) + 14;
            if (x >= left && x < left + w) {
                return i;
            }
            left += w;
        }
        return -1;
    }

    @Override
    protected void paintComponent(java.awt.Graphics g) {
        if (toggle == null) {
            return;
        }
        java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
        g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        java.awt.Color accent = Colors.color("Button.default.background", "#0078D4", "#0069CC");
        java.awt.Color off = Colors.color("Component.borderColor", "#3C3C3C", "#D8D8D8");
        int h = 16;
        int y = (getHeight() - h) / 2;
        int current = toggle.current.getAsInt();
        if (toggle.states.size() == 2) {
            int w = 32;
            int x = getWidth() - w;
            g2.setColor(current == 1 ? accent : off);
            g2.fillRoundRect(x, y, w, h, h, h);
            g2.setColor(java.awt.Color.WHITE);
            int knob = h - 4;
            g2.fillOval(current == 1 ? x + w - knob - 2 : x + 2, y + 2, knob, knob);
        } else {
            g2.setFont(font());
            java.awt.FontMetrics fm = g2.getFontMetrics();
            int x = getWidth() - getPreferredSize().width;
            g2.setColor(off);
            g2.drawRoundRect(x, y, getPreferredSize().width - 1, h - 1, 6, 6);
            for (int i = 0; i < toggle.states.size(); i++) {
                String s = toggle.states.get(i);
                int w = fm.stringWidth(s) + 14;
                if (i == current) {
                    g2.setColor(accent);
                    g2.fillRoundRect(x, y, w, h, 6, 6);
                    g2.setColor(java.awt.Color.WHITE);
                } else {
                    g2.setColor(Colors.color("VSCodeLook.descriptionForeground", "#8C8C8C", "#606060"));
                }
                g2.drawString(s, x + 7, y + (h + fm.getAscent() - fm.getDescent()) / 2);
                x += w;
            }
        }
        g2.dispose();
    }
}
