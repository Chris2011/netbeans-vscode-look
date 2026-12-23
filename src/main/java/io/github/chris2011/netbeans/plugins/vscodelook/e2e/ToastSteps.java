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

    /** Texts of the tables in {@code c}, cell by cell. */
    private static String cells(Container c) {
        StringBuilder out = new StringBuilder();
        for (Component child : c.getComponents()) {
            if (child instanceof javax.swing.JTable) {
                javax.swing.table.TableModel m = ((javax.swing.JTable) child).getModel();
                for (int row = 0; row < m.getRowCount(); row++) {
                    for (int col = 0; col < m.getColumnCount(); col++) {
                        out.append(m.getValueAt(row, col)).append('|');
                    }
                }
            } else if (child instanceof Container) {
                out.append(cells((Container) child));
            }
        }
        return out.toString();
    }

    private static void press(String title, java.util.Set<String> before) throws Exception {
        onEdt(() -> {
            before.addAll(io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows.windows().keySet());
            org.openide.filesystems.FileUtil.getConfigObject(title, javax.swing.Action.class).actionPerformed(
                    new java.awt.event.ActionEvent(title, 0, ""));
            return null;
        });
    }

    /** The toast and the entry are in the project window; the main window has neither, and it gets those of its own. */
    public Boolean exceptionInProjectWindow() throws Exception {
        java.util.Set<String> before = new java.util.HashSet<>();
        press(String.valueOf(org.openide.filesystems.FileUtil.getConfigFile("Shortcuts/DSA-N.shadow").getAttribute("originalFile")), before);
        String mode = waitForValue(() -> onEdt(() -> io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows.windows().keySet()
                .stream().filter(m -> !before.contains(m)).findFirst().orElse("")), m -> !m.isEmpty());
        JFrame main = onEdt(() -> (JFrame) WindowManager.getDefault().getMainWindow());
        waitForValue(() -> onEdt(() -> io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows.layoutReport(mode)), r -> r.startsWith("empty editor"));
        JFrame window = onEdt(() -> (JFrame) SwingUtilities.getWindowAncestor(WindowManager.getDefault().findMode(mode).getSelectedTopComponent()));
        StringBuilder bad = new StringBuilder();
        try {
            for (JFrame in : new JFrame[] {window, main}) {
                String name = in == main ? "main" : "project";
                onEdt(() -> {
                    for (JComponent t : Toasts.components()) {
                        ((AbstractButton) named(t, "toast.close")).doClick();
                    }
                    in.toFront();
                    in.requestFocus();
                    return null;
                });
                if (!waitFor(() -> in.isActive())) {
                    throw new AssertionError("the " + name + " window does not become active");
                }
                org.openide.util.Exceptions.printStackTrace(new IllegalStateException("E2E exception " + name));
                waitForValue(() -> onEdt(() -> String.valueOf(Toasts.shown().size())), n -> !"0".equals(n));
                Thread.sleep(700);
                snapshot(in, "exception-" + name + ".png");
                boolean there = onEdt(() -> Toasts.components().size() == 1
                        && SwingUtilities.getWindowAncestor(Toasts.components().get(0)) == in);
                String own = onEdt(() -> cells(window.getContentPane()));
                String center = onEdt(() -> {
                    TopComponent tc = WindowManager.getDefault().findTopComponent(CENTER);
                    tc.open();
                    return cells(tc);
                });
                boolean inWindow = own.contains("Unexpected Exception");
                boolean inMain = center.contains("Unexpected Exception");
                if (!there || !inWindow || inMain != (in == main)) {
                    bad.append(name).append(": toast there ").append(there).append(", in the project window ").append(own)
                            .append(", in the main window ").append(center).append("; ");
                }
            }
        } finally {
            onEdt(() -> {
                for (JComponent t : Toasts.components()) {
                    ((AbstractButton) named(t, "toast.close")).doClick();
                }
                WindowManager.getDefault().findTopComponent(CENTER).close();
                io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows.closeWindow(mode);
                return null;
            });
        }
        if (bad.length() > 0) {
            throw new AssertionError(bad);
        }
        return true;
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
