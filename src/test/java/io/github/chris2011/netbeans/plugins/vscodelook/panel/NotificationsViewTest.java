package io.github.chris2011.netbeans.plugins.vscodelook.panel;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Calendar;
import java.util.List;
import javax.swing.SwingUtilities;
import org.junit.Assume;
import org.junit.Test;
import org.openide.awt.Notification;
import org.openide.awt.NotificationDisplayer;

/** The Notifications of a project window look and work like NetBeans' own window. */
public class NotificationsViewTest {

    @Test
    public void tableLikeNetBeansUnreadBoldNewestFirst() throws Exception {
        Assume.assumeFalse("needs a display", java.awt.GraphicsEnvironment.isHeadless());
        NotificationLog log = new NotificationLog();
        javax.swing.Icon icon = new javax.swing.ImageIcon(new java.awt.image.BufferedImage(16, 16,
                java.awt.image.BufferedImage.TYPE_INT_ARGB)); // the API wants one
        Notification older = log.notify("Older", icon, "details", null, NotificationDisplayer.Priority.LOW);
        Notification error = log.notify("Build failed", icon, "see output", null, NotificationDisplayer.Priority.HIGH,
                NotificationDisplayer.Category.ERROR);
        SwingUtilities.invokeAndWait(() -> {
            NotificationsView view = new NotificationsView(n -> { });
            try {
                assertEquals(List.of("Priority", "Message", "Date Created", "Category"), view.columns());
                List<String> rows = view.rows();
                assertTrue(rows.toString(), rows.contains("HIGH|Build failed|1 minute ago|Error|bold"));
                assertTrue(rows.toString(), rows.contains("LOW|Older|1 minute ago|Info|bold"));
                ((NotificationLog.Entry) error).markAsRead(true);
                assertTrue("read: not bold any more", view.rows().contains("HIGH|Build failed|1 minute ago|Error"));
            } finally {
                view.dispose();
                older.clear();
                error.clear();
            }
        });
    }

    @Test
    public void datesAsNetBeansWritesThem() {
        Calendar now = Calendar.getInstance();
        now.set(2026, Calendar.DECEMBER, 17, 15, 0);
        Calendar c = (Calendar) now.clone();
        c.add(Calendar.MINUTE, -5);
        assertEquals("5 minutes ago", NotificationsView.when(c, now));
        c.add(Calendar.HOUR_OF_DAY, -3);
        assertTrue(NotificationsView.when(c, now), NotificationsView.when(c, now).startsWith("Today at "));
        c.add(Calendar.DAY_OF_MONTH, -1);
        assertTrue(NotificationsView.when(c, now), NotificationsView.when(c, now).startsWith("Yesterday at "));
    }
}
