package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityItem;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import java.io.File;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import javax.swing.SwingUtilities;

/** Helpers shared by the E2E step groups: EDT calls, waiting, activity bar clicks, snapshots. */
public abstract class E2ESupport {

    /** Paints the main window into a PNG next to the result file, for a visual check. */
    protected static Boolean snapshot(String name) throws Exception {
        SideBar.show("explorer", false);
        waitFor(() -> SideBar.isShowing("explorer"));
        Thread.sleep(1500); // trees and editor settle
        return snapshotRaw(name);
    }

    /** The other theme; returns when it is there: how long the IDE did not answer at most, in ms. */
    protected static long switchTheme() throws Exception {
        onEdt(() -> {
            io.github.chris2011.netbeans.plugins.vscodelook.theme.ThemeSwitch.toggle();
            return null;
        });
        long longest = 0;
        long end = System.currentTimeMillis() + 60_000;
        boolean busy = true;
        while (busy && System.currentTimeMillis() < end) {
            long asked = System.nanoTime();
            busy = onEdt(() -> io.github.chris2011.netbeans.plugins.vscodelook.theme.ThemeSwitch.busy());
            longest = Math.max(longest, (System.nanoTime() - asked) / 1_000_000);
            Thread.sleep(20);
        }
        if (busy) {
            throw new AssertionError("the theme was not switched");
        }
        return longest;
    }

    /** Paints any window (e.g. a project window) into a PNG next to the result file. */
    protected static void snapshot(java.awt.Window window, String name) throws Exception {
        java.awt.image.BufferedImage img = onEdt(() -> {
            java.awt.Container root = ((javax.swing.RootPaneContainer) window).getRootPane();
            java.awt.image.BufferedImage i = new java.awt.image.BufferedImage(root.getWidth(), root.getHeight(),
                    java.awt.image.BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D g = i.createGraphics();
            root.paint(g);
            g.dispose();
            return i;
        });
        javax.imageio.ImageIO.write(img, "png", new File(new File(System.getProperty(E2EScenario.PROP)).getParentFile(), name));
    }

    protected static <T> T find(java.awt.Container c, Class<T> type) {
        for (java.awt.Component child : c.getComponents()) {
            if (type.isInstance(child) && child.isShowing()) {
                return type.cast(child);
            }
            T t = child instanceof java.awt.Container ? find((java.awt.Container) child, type) : null;
            if (t != null) {
                return t;
            }
        }
        return null;
    }

    protected static Boolean snapshotRaw(String name) throws Exception {
        java.awt.image.BufferedImage img = onEdt(() -> {
            javax.swing.JRootPane root = ((javax.swing.JFrame) org.openide.windows.WindowManager.getDefault().getMainWindow()).getRootPane();
            java.awt.image.BufferedImage i = new java.awt.image.BufferedImage(root.getWidth(), root.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D g = i.createGraphics();
            root.paint(g);
            g.dispose();
            return i;
        });
        File out = new File(new File(System.getProperty(E2EScenario.PROP)).getParentFile(), name);
        return javax.imageio.ImageIO.write(img, "png", out);
    }

    protected static ActivityItem item(String view) {
        return ActivityBar.TOP.stream().filter(i -> view.equals(i.viewId)).findFirst().orElseThrow();
    }

    protected static File projectB() {
        String dirs = System.getProperty(E2EScenario.PROP + ".projects");
        return dirs == null ? null : new File(dirs.split(";")[1]);
    }

    protected static void click(ActivityItem item) throws Exception {
        onEdt(() -> {
            ActivityBar.activate(item, E2ESupport.class);
            return null;
        });
    }

    protected static <T> T onEdt(Callable<T> c) throws Exception {
        Object[] out = new Object[1];
        Exception[] err = new Exception[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                out[0] = c.call();
            } catch (Exception ex) {
                err[0] = ex;
            }
        });
        if (err[0] != null) {
            throw err[0];
        }
        @SuppressWarnings("unchecked")
        T t = (T) out[0];
        return t;
    }

    protected static boolean waitFor(BooleanSupplier condition) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (System.nanoTime() < end) {
            if (onEdt(condition::getAsBoolean)) {
                return true;
            }
            Thread.sleep(200);
        }
        return false;
    }

    /** Polls {@code value} until {@code ok} accepts it (30 s); returns the last value either way, for the report. */
    protected static String waitForValue(java.util.concurrent.Callable<String> value,
            java.util.function.Predicate<String> ok) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        String last = null;
        while (System.nanoTime() < end) {
            last = value.call();
            if (ok.test(last)) {
                return last;
            }
            Thread.sleep(200);
        }
        return last;
    }
}
