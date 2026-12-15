package io.github.chris2011.netbeans.plugins.vscodelook.common;

import java.awt.AlphaComposite;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import javax.swing.Icon;
import org.openide.util.ImageUtilities;

/**
 * Single-color SVG icons (icons/*.svg, 24x24) painted in the current Graphics color,
 * so one file serves the inactive, hover and active state.
 */
public final class ActivityIcons {

    private ActivityIcons() {
    }

    /** The icon in a fixed theme color, for places that do not set the Graphics color (lists, menus). */
    static Icon colored(String name, int size, java.util.function.Supplier<java.awt.Color> color) {
        Icon icon = get(name, size);
        return new Icon() {
            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setColor(color.get());
                icon.paintIcon(c, g2, x, y);
                g2.dispose();
            }

            @Override
            public int getIconWidth() {
                return size;
            }

            @Override
            public int getIconHeight() {
                return size;
            }
        };
    }

    /** Our icon in the theme's text color. */
    public static Icon text(String name, int size) {
        return colored(name, size, () -> Colors.color("Label.foreground", "#CCCCCC", "#202020"));
    }

    public static Icon get(String name, int size) {
        // a full resource path (contributed by another plugin, see EXTENDING.md) or one of our icons/*.svg
        Icon own = ImageUtilities.loadImageIcon(name.contains("/") ? name
                : "io/github/chris2011/netbeans/plugins/vscodelook/icons/" + name + ".svg", false);
        Icon svg = own != null ? own
                : ImageUtilities.loadImageIcon("io/github/chris2011/netbeans/plugins/vscodelook/icons/plugins.svg", false);
        return new Icon() {
            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                if (svg == null) {
                    return;
                }
                Graphics2D g2 = (Graphics2D) g;
                double scale = g2.getTransform().getScaleX(); // HiDPI: render at device pixels
                int px = (int) Math.ceil(size * scale);
                BufferedImage img = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
                Graphics2D ig = img.createGraphics();
                ig.scale(px / (double) svg.getIconWidth(), px / (double) svg.getIconHeight());
                svg.paintIcon(c, ig, 0, 0);
                ig.setComposite(AlphaComposite.SrcIn);
                ig.setColor(g2.getColor());
                ig.fillRect(0, 0, svg.getIconWidth(), svg.getIconHeight());
                ig.dispose();
                g2.drawImage(img, x, y, size, size, null);
            }

            @Override
            public int getIconWidth() {
                return size;
            }

            @Override
            public int getIconHeight() {
                return size;
            }
        };
    }
}
