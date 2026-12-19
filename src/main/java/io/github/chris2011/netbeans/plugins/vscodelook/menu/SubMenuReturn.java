package io.github.chris2011.netbeans.plugins.vscodelook.menu;

import java.awt.AWTEvent;
import java.awt.Component;
import java.awt.EventQueue;
import java.awt.Toolkit;
import java.awt.event.MouseEvent;
import javax.swing.JPopupMenu;
import javax.swing.MenuElement;
import javax.swing.MenuSelectionManager;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * The way back from a submenu (FlatLaf protects the way into it with its "safe triangle"): while a deeper submenu is
 * open and the mouse moves through its parent menu, the items it only passes are not selected (that would close the
 * submenu and open theirs); the item the mouse comes to rest on is. Mouse movement in a parent menu is held until
 * the mouse rests ({@link #REST_MS}) or at most {@link #MAX_HOLD_MS}, then only the last position is delivered.
 * Uses {@link EventQueue#push}, the public way FlatLaf itself filters menu mouse events; everything else passes.
 */
public final class SubMenuReturn extends EventQueue {

    /** Option: an open submenu is protected on the way back. */
    public static final String OPTION = "submenuWayBack";
    static final int REST_MS = 90;
    static final int MAX_HOLD_MS = 400;

    private static SubMenuReturn installed;

    private MouseEvent held;
    private long holdingSince;
    private final Timer rest = new Timer(REST_MS, e -> release());

    private SubMenuReturn() {
        rest.setRepeats(false);
    }

    /** On (once). Call on the EDT. */
    public static synchronized void install() {
        if (installed == null) {
            installed = new SubMenuReturn();
            Toolkit.getDefaultToolkit().getSystemEventQueue().push(installed);
        }
    }

    /** Off: delivers what it holds and stops filtering (it stays in the queue chain, passing everything). */
    public static synchronized void uninstall() {
        if (installed != null) {
            installed.release();
            installed.off = true;
            installed = null;
        }
    }

    private boolean off;

    @Override
    protected void dispatchEvent(AWTEvent event) {
        if (!off && event instanceof MouseEvent && isMove(event.getID())) {
            MouseEvent e = (MouseEvent) event;
            if (holds(e.getComponent(), MenuSelectionManager.defaultManager().getSelectedPath())
                    && io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings.prefs().getBoolean(OPTION, true)) {
                long now = System.currentTimeMillis();
                if (held == null) {
                    holdingSince = now;
                }
                held = e;
                if (now - holdingSince < MAX_HOLD_MS) {
                    rest.restart(); // delivered when the mouse rests
                    return;
                }
                release(); // moving long: deliver now, the user means it
                return;
            }
        }
        if (held != null && event instanceof MouseEvent) {
            release(); // a click or a move elsewhere: the held position first, in order
        }
        super.dispatchEvent(event);
    }

    private static boolean isMove(int id) {
        return id == MouseEvent.MOUSE_MOVED || id == MouseEvent.MOUSE_ENTERED || id == MouseEvent.MOUSE_EXITED;
    }

    /**
     * A mouse event to hold: over an item of a menu popup that is not the deepest open one (a submenu below it is
     * open), on another item than the one that opened that submenu.
     */
    static boolean holds(Component c, MenuElement[] path) {
        JPopupMenu popup = c instanceof JPopupMenu ? (JPopupMenu) c
                : c == null ? null : (JPopupMenu) SwingUtilities.getAncestorOfClass(JPopupMenu.class, c);
        if (popup == null) {
            return false;
        }
        for (int i = 0; i < path.length; i++) {
            if (path[i] == popup) {
                boolean deeperOpen = i + 2 < path.length && path[i + 2] instanceof JPopupMenu;
                boolean onOpener = i + 1 < path.length && path[i + 1] == c;
                return deeperOpen && !onOpener;
            }
        }
        return false;
    }

    /** Delivers the last held movement: the item there gets selected now (an "entered" first, as it never got one). */
    private void release() {
        rest.stop();
        MouseEvent e = held;
        held = null;
        if (e == null) {
            return;
        }
        Component c = e.getComponent();
        if (c != null && c.isShowing() && e.getID() != MouseEvent.MOUSE_EXITED) {
            super.dispatchEvent(new MouseEvent(c, MouseEvent.MOUSE_ENTERED, e.getWhen(), e.getModifiersEx(),
                    e.getX(), e.getY(), e.getXOnScreen(), e.getYOnScreen(), 0, false, MouseEvent.NOBUTTON));
            super.dispatchEvent(new MouseEvent(c, MouseEvent.MOUSE_MOVED, e.getWhen(), e.getModifiersEx(),
                    e.getX(), e.getY(), e.getXOnScreen(), e.getYOnScreen(), 0, false, MouseEvent.NOBUTTON));
        }
    }
}
