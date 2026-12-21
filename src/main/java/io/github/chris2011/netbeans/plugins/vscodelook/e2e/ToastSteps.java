package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.panel.NotificationLog;
import io.github.chris2011.netbeans.plugins.vscodelook.panel.Toasts;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLayeredPane;
import javax.swing.SwingUtilities;
import org.openide.awt.Notification;
import org.openide.awt.NotificationDisplayer;
import org.openide.awt.NotificationDisplayer.Category;
import org.openide.awt.NotificationDisplayer.Priority;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/** Notifications as toasts (SPEC.md 2z): at most three, they stay, close, action, Show Details, option off. */
final class ToastSteps extends E2ESupport {

    private static final String CENTER = "NotificationCenterTopComponent";

    static Component named(Container c, String name) {
        for (Component child : c.getComponents()) {
            if (name.equals(child.getName())) {
                return child;
            }
            Component found = child instanceof Container ? named((Container) child, name) : null;
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static JComponent toast(String title) {
        List<String> shown = Toasts.shown();
        int i = shown.indexOf(title);
        return i < 0 ? null : Toasts.components().get(i);
    }

    /** Ours among the shown ones, oldest first. */
    private static String ours() {
        List<String> out = new ArrayList<>();
        for (String t : Toasts.shown()) {
            if (t.startsWith("E2E toast")) {
                out.add(t.substring("E2E toast ".length()));
            }
        }
        return out.toString();
    }

    public Boolean toasts() throws Exception {
        JFrame main = onEdt(() -> (JFrame) WindowManager.getDefault().getMainWindow());
        onEdt(() -> {
            main.toFront();
            return null;
        });
        NotificationDisplayer d = NotificationDisplayer.getDefault();
        javax.swing.Icon none = new javax.swing.ImageIcon(new java.awt.image.BufferedImage(16, 16,
                java.awt.image.BufferedImage.TYPE_INT_ARGB)); // the API wants one
        AtomicBoolean ran = new AtomicBoolean();
        List<Notification> notes = new ArrayList<>();
        notes.add(d.notify("E2E toast 1", none, "The first one", null, Priority.NORMAL));
        notes.add(d.notify("E2E toast 2", none, "The second one", null, Priority.NORMAL));
        notes.add(d.notify("E2E toast 3", none, "A long text of an error. ".repeat(20), null, Priority.HIGH, Category.ERROR));
        notes.add(d.notify("E2E toast 4", none, "Run the action of the notification", e -> ran.set(true), Priority.NORMAL,
                Category.WARNING));
        String three = waitForValue(() -> onEdt(ToastSteps::ours), "[2, 3, 4]"::equals);
        Thread.sleep(600);
        snapshot(main, "toasts.png");
        // at the bottom right of the window, above its status bar, one above the other, the newest at the bottom
        String place = onEdt(() -> {
            JLayeredPane layers = main.getLayeredPane();
            StringBuilder out = new StringBuilder();
            int lastBottom = -1;
            for (JComponent t : Toasts.components()) {
                Rectangle r = SwingUtilities.convertRectangle(t.getParent(), t.getBounds(), layers);
                if (!t.isShowing() || r.x < layers.getWidth() / 2 || r.x + r.width > layers.getWidth()
                        || r.y + r.height > layers.getHeight() - 20 || r.y < lastBottom) {
                    out.append(r).append(' ');
                }
                lastBottom = r.y + r.height;
            }
            return out.toString() + "of " + layers.getSize();
        });
        // they stay
        Thread.sleep(3000);
        String stay = onEdt(ToastSteps::ours);
        // close one
        onEdt(() -> {
            ((AbstractButton) named(toast("E2E toast 2"), "toast.close")).doClick();
            return null;
        });
        String closed = waitForValue(() -> onEdt(ToastSteps::ours), "[3, 4]"::equals);
        // the details of 4 are its action: runs it and closes it
        onEdt(() -> {
            Component l = named(toast("E2E toast 4"), "toast.details");
            l.dispatchEvent(new MouseEvent(l, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 2, 2, 1, false,
                    MouseEvent.BUTTON1));
            return null;
        });
        String action = waitForValue(() -> onEdt(ToastSteps::ours), "[3]"::equals);
        // 3 is cut: Show Details opens NetBeans' Notifications
        boolean cut = onEdt(() -> named(toast("E2E toast 3"), "toast.showDetails") != null);
        onEdt(() -> {
            ((AbstractButton) named(toast("E2E toast 3"), "toast.showDetails")).doClick();
            return null;
        });
        boolean center = waitFor(() -> {
            TopComponent tc = WindowManager.getDefault().findTopComponent(CENTER);
            return tc != null && tc.isOpened();
        });
        Thread.sleep(500);
        snapshot(main, "toasts-details.png");
        String afterDetails = onEdt(ToastSteps::ours);
        onEdt(() -> {
            TopComponent tc = WindowManager.getDefault().findTopComponent(CENTER);
            if (tc != null) {
                tc.close();
            }
            return null;
        });
        // cleared by its sender: gone at once
        Notification five = d.notify("E2E toast 5", none, "Cleared by its sender", null, Priority.NORMAL);
        String fiveShown = waitForValue(() -> onEdt(ToastSteps::ours), "[5]"::equals);
        five.clear();
        String fiveGone = waitForValue(() -> onEdt(ToastSteps::ours), "[]"::equals);
        // option off: NetBeans' balloon again, no toast
        onEdt(() -> {
            Settings.prefs().putBoolean(Toasts.KEY, false);
            return null;
        });
        Notification six = d.notify("E2E toast 6", none, "As a balloon", null, Priority.NORMAL);
        Thread.sleep(1000);
        String off = onEdt(ToastSteps::ours);
        onEdt(() -> {
            Settings.prefs().remove(Toasts.KEY);
            return null;
        });
        six.clear();
        // all of them stay in the Notifications
        int logged = onEdt(() -> NotificationLog.entries().size());
        for (Notification n : notes) {
            n.clear();
        }
        if (!"[2, 3, 4]".equals(three) || !place.startsWith("of ") || !"[2, 3, 4]".equals(stay) || !"[3, 4]".equals(closed)
                || !ran.get() || !"[3]".equals(action) || !cut || !center || !"[]".equals(afterDetails)
                || !"[5]".equals(fiveShown) || !"[]".equals(fiveGone) || !"[]".equals(off) || logged < 4) {
            throw new AssertionError("three " + three + ", place " + place + ", stay " + stay + ", closed " + closed
                    + ", action ran " + ran.get() + " " + action + ", cut " + cut + ", center " + center + " " + afterDetails
                    + ", cleared " + fiveShown + fiveGone + ", off " + off + ", logged " + logged);
        }
        return true;
    }
}
