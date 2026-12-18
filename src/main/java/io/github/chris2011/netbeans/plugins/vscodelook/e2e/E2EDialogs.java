package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dialog;
import java.awt.Window;
import java.awt.event.WindowEvent;
import java.util.HashSet;
import java.util.Set;
import javax.swing.AbstractButton;

/** E2E: dialogs a click brings up. Call on the EDT. */
final class E2EDialogs {

    private E2EDialogs() {
    }

    static Set<Window> showing() {
        Set<Window> out = new HashSet<>();
        for (Window w : Window.getWindows()) {
            if (w instanceof Dialog && w.isShowing()) {
                out.add(w);
            }
        }
        return out;
    }

    /** Closes the dialogs that are not in {@code before}; their titles, "" when there is none. */
    static String closeNew(Set<Window> before) {
        StringBuilder sb = new StringBuilder();
        for (Window w : showing()) {
            if (!before.contains(w)) {
                sb.append('[').append(((Dialog) w).getTitle()).append(']');
                w.dispatchEvent(new WindowEvent(w, WindowEvent.WINDOW_CLOSING));
            }
        }
        return sb.toString();
    }

    static AbstractButton link(Container in, String text) {
        for (Component c : in.getComponents()) {
            if (c instanceof AbstractButton && String.valueOf(((AbstractButton) c).getText()).contains(text)) {
                return (AbstractButton) c;
            }
            AbstractButton deeper = c instanceof Container ? link((Container) c, text) : null;
            if (deeper != null) {
                return deeper;
            }
        }
        return null;
    }
}
