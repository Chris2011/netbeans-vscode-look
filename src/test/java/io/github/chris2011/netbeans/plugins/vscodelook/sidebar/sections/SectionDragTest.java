package io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections;

import io.github.chris2011.netbeans.plugins.vscodelook.ActivityBarAccess;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.image.BufferedImage;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import org.junit.Assume;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** What a dragged section shows over the activity bar: a frame on an icon, a line between two. */
public class SectionDragTest {

    @Test
    public void frameOnAnIconLineBetweenTwo() throws Exception {
        Assume.assumeFalse("needs a display", GraphicsEnvironment.isHeadless());
        Settings.prefs().clear();
        ActivityBarAccess.useViews("explorer", "search", "scm", "services");
        SwingUtilities.invokeAndWait(() -> {
            JFrame f = new JFrame();
            ActivityBar bar = new ActivityBar();
            f.getContentPane().add(bar, BorderLayout.WEST);
            f.getContentPane().setPreferredSize(new Dimension(300, 700));
            f.pack();
            SectionDrag.Layer layer = new SectionDrag.Layer(f.getRootPane(), "explorer.files", null, false);
            f.setGlassPane(layer);
            layer.setVisible(true);
            f.validate();
            try {
                assertEquals("LLLLFFFFFFFFFFFFFFFFLLLL", marks(layer, f, bar.top.getComponent(0)));
                assertEquals("LLLLFFFFFFFFFFFFFFFFLLLL", marks(layer, f, bar.top.getComponent(2)));
                // Debugging, a window of NetBeans: nothing can go into it
                assertEquals("LLLL----------------LLLL", marks(layer, f, bar.top.getComponent(4)));
            } finally {
                layer.stop();
                f.dispose();
            }
        });
    }

    /** Every second pixel from the top of an icon to its bottom. */
    private static String marks(SectionDrag.Layer layer, JFrame f, Component icon) {
        StringBuilder s = new StringBuilder();
        for (int y = 0; y < icon.getHeight(); y += 2) {
            s.append(mark(layer, SwingUtilities.convertPoint(icon, icon.getWidth() / 2, y, f.getRootPane())));
        }
        return s.toString();
    }

    /** F: a frame, L: a line, -: nothing. */
    private static char mark(SectionDrag.Layer layer, Point p) {
        layer.over(p);
        BufferedImage img = new BufferedImage(layer.getWidth(), layer.getHeight(), BufferedImage.TYPE_INT_ARGB);
        layer.paint(img.getGraphics());
        int rows = 0;
        for (int y = 0; y < img.getHeight(); y++) {
            boolean some = false;
            for (int x = 0; x < img.getWidth(); x++) {
                some |= img.getRGB(x, y) != 0;
            }
            rows += some ? 1 : 0;
        }
        return rows == 0 ? '-' : rows < 5 ? 'L' : 'F';
    }
}
