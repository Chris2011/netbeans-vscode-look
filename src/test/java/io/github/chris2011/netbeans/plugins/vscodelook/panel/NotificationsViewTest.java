package io.github.chris2011.netbeans.plugins.vscodelook.panel;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.Calendar;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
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

    /** As NetBeans reports an exception: a link above the exception's name, in a panel of its own. */
    @Test
    public void detailsThatAreAComponentAreShownAndTheirLinkWorks() throws Exception {
        Assume.assumeFalse("needs a display", java.awt.GraphicsEnvironment.isHeadless());
        int[] clicks = new int[1];
        JPanel original = new JPanel(new GridBagLayout());
        JButton link = new JButton("<html><a href=\"_blank\">Show Details");
        link.addActionListener(e -> clicks[0] += e.getSource() == link ? 1 : 100);
        original.add(link, new GridBagConstraints(0, 0, 1, 1, 1, 0, GridBagConstraints.WEST, GridBagConstraints.NONE,
                new Insets(3, 0, 3, 0), 0, 0));
        original.add(new JLabel("java.lang.NullPointerException"), new GridBagConstraints(0, 1, 1, 1, 1, 0,
                GridBagConstraints.WEST, GridBagConstraints.NONE, new Insets(3, 0, 3, 0), 0, 0));
        javax.swing.Icon icon = new javax.swing.ImageIcon(new java.awt.image.BufferedImage(16, 16,
                java.awt.image.BufferedImage.TYPE_INT_ARGB));
        Notification n = new NotificationLog().notify("Unexpected Exception", icon, new JPanel(), original,
                NotificationDisplayer.Priority.SILENT, NotificationDisplayer.Category.ERROR);
        SwingUtilities.invokeAndWait(() -> {
            NotificationsView one = new NotificationsView(i -> { });
            NotificationsView two = new NotificationsView(i -> { });
            try {
                for (NotificationsView view : List.of(one, two)) { // every window has them, the original stays
                    assertTrue(view.select("Unexpected Exception"));
                    JLabel exception = find(view.details(), JLabel.class, "java.lang.NullPointerException");
                    JButton copy = find(view.details(), JButton.class, "<html><a href=\"_blank\">Show Details");
                    view.details().setSize(400, 300);
                    layout(view.details());
                    assertTrue("the link is above the exception", copy.getHeight() > 0 && copy.getY() < exception.getY());
                    copy.doClick(0);
                }
                assertEquals("each click presses the original link", 2, clicks[0]);
                assertEquals("the original keeps its parts", 2, original.getComponentCount());
            } finally {
                one.dispose();
                two.dispose();
                n.clear();
            }
        });
    }

    /** The panel at the right is narrow: messages stay readable, the details go below; wide it is NetBeans' layout. */
    @Test
    public void narrowPanelKeepsTheMessages() throws Exception {
        Assume.assumeFalse("needs a display", java.awt.GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            javax.swing.JFrame frame = new javax.swing.JFrame(); // never shown, but laid out
            NotificationsView view = new NotificationsView(i -> { });
            try {
                frame.add(view);
                frame.addNotify();
                frame.setSize(320, 800);
                frame.validate();
                view.arrange();
                frame.validate();
                assertEquals(List.of("Message", "Date Created"), view.columns());
                assertTrue("message column: " + view.messageWidth(), view.messageWidth() >= 120);
                frame.setSize(1200, 300);
                frame.validate();
                view.arrange();
                frame.validate();
                assertEquals(List.of("Priority", "Message", "Date Created", "Category"), view.columns());
                assertTrue("message column: " + view.messageWidth(), view.messageWidth() >= 250);
            } finally {
                view.dispose();
                frame.dispose();
            }
        });
    }

    private static <T extends Component> T find(Container in, Class<T> type, String text) {
        for (Component c : in.getComponents()) {
            String t = c instanceof JLabel ? ((JLabel) c).getText() : c instanceof JButton ? ((JButton) c).getText() : null;
            if (type.isInstance(c) && text.equals(t)) {
                return type.cast(c);
            }
            T deeper = c instanceof Container ? find((Container) c, type, text) : null;
            if (deeper != null) {
                return deeper;
            }
        }
        return null;
    }

    private static void layout(Container c) {
        c.doLayout();
        for (Component child : c.getComponents()) {
            if (child instanceof Container) {
                layout((Container) child);
            }
        }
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
