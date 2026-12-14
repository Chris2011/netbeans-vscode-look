package io.github.chris2011.netbeans.plugins.vscodelook.activitybar;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.junit.Assume;
import org.junit.Test;

/** Lays the bar out in a real frame, like it sits in the IDE's main window, and checks that every item is drawn. */
public class ActivityBarTest {

    @Test
    public void everyItemGetsASlotAndPaintsItsIcon() throws Exception {
        Assume.assumeFalse("needs a display", GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            JFrame frame = new JFrame();
            try {
                ActivityBar bar = new ActivityBar();
                frame.getContentPane().add(new JPanel(), BorderLayout.CENTER);
                frame.getContentPane().add(bar, BorderLayout.WEST);
                frame.setSize(800, 700);
                frame.addNotify(); // layout needs a peer; the frame is never shown
                frame.validate();

                List<JComponent> tabs = new ArrayList<>();
                collectTabs(bar, tabs);
                assertEquals(ActivityBar.TOP.size() + ActivityBar.BOTTOM.size(), tabs.size());

                BufferedImage img = new BufferedImage(bar.getWidth(), bar.getHeight(), BufferedImage.TYPE_INT_RGB);
                bar.paint(img.getGraphics());
                int background = Colors.color("ActivityBar.background", "#181818", "#F8F8F8").getRGB();
                for (JComponent tab : tabs) {
                    assertEquals(tab.getToolTipText() + " in bar of height " + bar.getHeight(), 48, tab.getHeight());
                    assertEquals(tab.getToolTipText(), 48, tab.getWidth());
                    java.awt.Point p = SwingUtilities.convertPoint(tab, 0, 0, bar);
                    assertTrue(tab.getToolTipText() + " draws nothing", hasPixelOtherThan(img, p.x, p.y, 48, 48, background));
                }
            } finally {
                frame.dispose();
            }
        });
    }

    private static void collectTabs(Container c, List<JComponent> out) {
        for (Component child : c.getComponents()) {
            if (child instanceof JComponent && ((JComponent) child).getToolTipText() != null) {
                out.add((JComponent) child);
            } else if (child instanceof Container) {
                collectTabs((Container) child, out);
            }
        }
    }

    private static boolean hasPixelOtherThan(BufferedImage img, int x0, int y0, int w, int h, int rgb) {
        for (int y = y0 + 4; y < y0 + h - 4; y++) {
            for (int x = x0 + 4; x < x0 + w - 4; x++) {
                if ((img.getRGB(x, y) & 0xFFFFFF) != (rgb & 0xFFFFFF)) {
                    return true;
                }
            }
        }
        return false;
    }
}
