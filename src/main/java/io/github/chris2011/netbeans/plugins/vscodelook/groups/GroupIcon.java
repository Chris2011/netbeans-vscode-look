package io.github.chris2011.netbeans.plugins.vscodelook.groups;

import io.github.chris2011.netbeans.plugins.vscodelook.theme.WorkspaceColors;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.Icon;
import javax.swing.UIManager;

/** The colored dot of a group. */
final class GroupIcon implements Icon {

    private final String color;

    /** Null: the workspace, only a ring. */
    GroupIcon(String color) {
        this.color = color;
    }

    @Override
    public void paintIcon(Component c, Graphics g0, int x, int y) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Color back = UIManager.getColor("Tree.background");
        g.setColor(color == null ? UIManager.getColor("Tree.foreground") : WorkspaceColors.mark(Color.decode(color), back == null ? Color.WHITE : back));
        int in = Zoom.scale(3);
        int size = getIconWidth() - 2 * in;
        if (color == null) {
            g.drawOval(x + in, y + in, size - 1, size - 1);
        } else {
            g.fillOval(x + in, y + in, size, size);
        }
        g.dispose();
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
