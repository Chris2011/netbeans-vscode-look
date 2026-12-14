package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import java.awt.event.MouseEvent;
import java.util.concurrent.Callable;
import java.util.function.BooleanSupplier;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;

/** EDT helpers for the in-process e2e tests. */
final class Edt {

    private Edt() {
    }

    static <T> T edt(Callable<T> c) throws Exception {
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

    static void click(JComponent c) throws Exception {
        mouse(c, MouseEvent.MOUSE_CLICKED);
    }

    static void mouse(JComponent c, int id) throws Exception {
        edt(() -> {
            c.dispatchEvent(new MouseEvent(c, id, System.currentTimeMillis(),
                    id == MouseEvent.MOUSE_CLICKED ? MouseEvent.BUTTON1_DOWN_MASK : 0, 10, 10, 1, false, MouseEvent.BUTTON1));
            return null;
        });
    }

    static boolean waitFor(BooleanSupplier condition) throws Exception {
        long end = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < end) {
            if (edt(condition::getAsBoolean)) {
                return true;
            }
            Thread.sleep(50);
        }
        return false;
    }
}
