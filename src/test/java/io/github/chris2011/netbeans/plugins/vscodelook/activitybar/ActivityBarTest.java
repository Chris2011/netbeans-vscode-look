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
                int background = Colors.color("ActivityBar.background", "#181818", "#FAFAFD").getRGB();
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

    @Test
    public void itemsAreHiddenInTheContextMenuAndComeBackToTheirPlace() throws Exception {
        Assume.assumeFalse("needs a display", GraphicsEnvironment.isHeadless());
        ActivityBar[] bar = new ActivityBar[1];
        try {
            SwingUtilities.invokeAndWait(() -> bar[0] = new ActivityBar());
            List<String> all = bar[0].topNames();
            tick(bar[0], "Services");
            tick(bar[0], "Navigator");
            List<String> less = new ArrayList<>(all);
            less.removeAll(List.of("Services", "Navigator"));
            assertEquals(less, bar[0].topNames());
            assertEquals("a drag keeps the place of hidden ones", ActivityBar.items().size(), bar[0].topOrder().size());
            tick(bar[0], "Services");
            tick(bar[0], "Navigator");
            assertEquals(all, bar[0].topNames());
        } finally {
            io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings.prefs()
                    .remove(io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings.HIDDEN_ITEMS);
            SwingUtilities.invokeAndWait(bar[0]::dispose);
        }
    }

    @Test
    public void theOrderIsByKeyAndTheIconsOfOlderVersionsStillCount() {
        ActivityItem explorer = new ActivityItem("Explorer", "projects", "explorer", null, null, null);
        ActivityItem search = new ActivityItem("Search", "search", "search", null, null, null);
        ActivityItem files = new ActivityItem("Files", "projects", "custom.explorer.files", null, null, null);
        List<ActivityItem> all = List.of(explorer, search, files);
        assertEquals(List.of(explorer, search, files), ActivityBar.ordered(all, List.of()));
        assertEquals("the same icon", List.of(files, search, explorer), ActivityBar.ordered(all, List.of("custom.explorer.files", "search", "explorer")));
        assertEquals(List.of(search, explorer, files), ActivityBar.ordered(all, List.of("search", "projects", "projects")));
    }

    private static void tick(ActivityBar bar, String name) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (Component c : ((JComponent) bar.top.getComponent(0)).getComponentPopupMenu().getComponents()) { // of an icon: the one of the bar
                if (name.equals(((javax.swing.JMenuItem) c).getText())) {
                    ((javax.swing.JMenuItem) c).doClick(0);
                }
            }
        });
        for (int i = 0; i < 20; i++) { // the option tells the bar
            Thread.sleep(20);
            SwingUtilities.invokeAndWait(() -> { });
        }
    }

    @Test
    public void aBarOfAnotherWindowLeavesOutWhatItDoesNotOfferAndKeepsTheirPlaces() throws Exception {
        Assume.assumeFalse("needs a display", GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            ActivityBar bar = new ActivityBar(new ActivityHost() {
                @Override
                public boolean offers(ActivityItem item) {
                    return item.windowId == null;
                }

                @Override
                public boolean isActive(ActivityItem item) {
                    return false;
                }

                @Override
                public void activate(ActivityItem item, Object source) {
                }

                @Override
                public int badge(ActivityItem item) {
                    return 0;
                }

                @Override
                public boolean isShowing(String view) {
                    return false;
                }

                @Override
                public void show(String view) {
                }

                @Override
                public void searchFor(String text) {
                }

                @Override
                public void searchIn(String include) {
                }

                @Override
                public io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalPanel terminal() {
                    return null;
                }

                @Override
                public void select(org.openide.nodes.Node[] nodes) {
                }
            });
            try {
                assertTrue(bar.topNames().toString(), bar.topNames().contains("Explorer") && bar.topNames().contains("Navigator") && !bar.topNames().contains("Test Results"));
                List<String> all = new ArrayList<>();
                ActivityBar.ordered(ActivityBar.items(), io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings.itemOrder())
                        .forEach(i -> all.add(i.key()));
                assertEquals("nothing dragged: the order of all items", all, bar.topOrder());
            } finally {
                bar.dispose();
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
