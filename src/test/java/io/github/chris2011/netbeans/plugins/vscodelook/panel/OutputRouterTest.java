package io.github.chris2011.netbeans.plugins.vscodelook.panel;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.junit.After;
import org.junit.Test;
import org.openide.windows.IOContainer;

/** Output tabs go to the window they are used in and survive the move. */
public class OutputRouterTest {

    private static final class Owner implements IOContainer.CallBacks {
        int closed;

        @Override
        public void closed() {
            closed++;
        }

        @Override
        public void selected() {
        }

        @Override
        public void activated() {
        }

        @Override
        public void deactivated() {
        }
    }

    @After
    public void tearDown() {
        OutputRouter.main = null;
        OutputRouter.active = () -> null;
    }

    @Test
    public void tabsFollowTheWindowAndStayOpen() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            OutputView main = new OutputView(() -> { }); // stands for NetBeans' Output: same contract
            int[] revealed = new int[1];
            OutputView window = new OutputView(() -> revealed[0]++);
            OutputRouter.main = main;
            OutputRouter router = new OutputRouter();

            JPanel build = new JPanel();
            Owner owner = new Owner();
            router.add(build, owner);
            router.setTitle(build, "<html><b>Build (app)</b></html>");
            assertEquals("from the main window", java.util.List.of("Build (app)"), main.titles());

            OutputRouter.active = () -> window; // the next run is started in the project window
            router.requestVisible();
            router.select(build);
            assertEquals(java.util.List.of(), main.titles());
            assertEquals("the same tab, with its title", java.util.List.of("Build (app)"), window.titles());
            assertEquals(1, revealed[0]);

            JPanel run = new JPanel();
            Owner second = new Owner();
            router.add(run, second);
            router.setTitle(run, "Run (app)");
            OutputRouter.active = () -> null; // back in the main window: output of the project stays with it
            router.select(run);
            assertEquals(java.util.List.of("Build (app)", "Run (app)"), window.titles());

            OutputRouter.release(window); // the project window closes
            assertEquals(java.util.List.of(), window.titles());
            assertEquals(2, main.titles().size());
            assertEquals("moving is not closing", 0, owner.closed + second.closed);

            router.remove(build);
            assertEquals(1, owner.closed);
            assertEquals(java.util.List.of("Run (app)"), main.titles());
        });
    }

    @Test
    public void notificationsAreKeptUntilCleared() {
        NotificationLog log = new NotificationLog();
        int before = NotificationLog.entries().size();
        org.openide.awt.Notification n = log.notify("Update", new javax.swing.ImageIcon(new byte[0]), "1 plugin", e -> { },
                org.openide.awt.NotificationDisplayer.Priority.NORMAL);
        assertEquals("Update", NotificationLog.entries().get(0).title);
        assertTrue(NotificationLog.entries().size() == before + 1);
        n.clear();
        assertFalse(NotificationLog.entries().contains(n));
    }
}
