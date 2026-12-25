package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import com.jediterm.terminal.ui.JediTermWidget;
import io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalPanel;
import io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalProfiles;
import io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalSession;
import java.awt.Cursor;
import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.io.File;
import org.openide.loaders.DataObject;
import org.openide.windows.TopComponent;

/** Web addresses and files in a terminal: a line under the mouse, a hand with Ctrl, Ctrl+Click opens them. */
final class TerminalLinkSteps extends E2ESupport {

    Boolean links() throws Exception {
        File b = projectB();
        TerminalPanel panel = onEdt(TerminalPanel::get);
        onEdt(() -> {
            panel.killAll();
            panel.newTerminal(TerminalProfiles.preferred(), b);
            return null;
        });
        waitFor(() -> panel.sessions().size() == 1 && panel.sessions().get(0).screenText().contains(b.getName()));
        TerminalSession s = onEdt(() -> panel.sessions().get(0));
        onEdt(() -> {
            s.send("echo error in pom.xml:3 see http://localhost:1/help" + (TerminalProfiles.isWindows() ? "\r" : "\n"));
            return null;
        });
        waitFor(() -> s.screenText().lines().anyMatch(l -> l.startsWith("error in pom.xml:3") || l.equals("error")));
        com.jediterm.terminal.ui.TerminalPanel cells = ((JediTermWidget) s.component).getTerminalPanel();
        String web = onEdt(() -> hover(cells, find(cells, "http://localhost:1/help")));
        Point file = onEdt(() -> find(cells, "pom.xml:3"));
        String local = onEdt(() -> hover(cells, file));
        Thread.sleep(300);
        snapshotRaw("terminal-links.png");
        onEdt(() -> {
            for (int id : new int[] {MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED}) {
                cells.dispatchEvent(event(cells, id, file, InputEvent.CTRL_DOWN_MASK, MouseEvent.BUTTON1));
            }
            return null;
        });
        boolean opened = waitFor(() -> {
            TopComponent tc = TopComponent.getRegistry().getActivated();
            DataObject d = tc == null ? null : tc.getLookup().lookup(DataObject.class);
            return d != null && d.getPrimaryFile().getNameExt().equals("pom.xml");
        });
        onEdt(() -> {
            panel.killAll();
            panel.close();
            return null;
        });
        if (!web.equals("text, hand, text, hand") || !local.equals(web) || !opened) {
            throw new AssertionError("address: " + web + ", file: " + local + ", opened " + opened);
        }
        return true;
    }

    /** The cursors over a link: without Ctrl, with the key, after it, with Ctrl while moving. */
    private static String hover(com.jediterm.terminal.ui.TerminalPanel cells, Point p) {
        if (p == null) {
            return "no link";
        }
        cells.dispatchEvent(event(cells, MouseEvent.MOUSE_MOVED, p, 0, 0));
        String without = cursor(cells);
        cells.processKeyEvent(new KeyEvent(cells, KeyEvent.KEY_PRESSED, 0, InputEvent.CTRL_DOWN_MASK, KeyEvent.VK_CONTROL, KeyEvent.CHAR_UNDEFINED));
        String key = cursor(cells);
        cells.processKeyEvent(new KeyEvent(cells, KeyEvent.KEY_RELEASED, 0, 0, KeyEvent.VK_CONTROL, KeyEvent.CHAR_UNDEFINED));
        String released = cursor(cells);
        cells.dispatchEvent(event(cells, MouseEvent.MOUSE_MOVED, p, InputEvent.CTRL_DOWN_MASK, 0));
        return String.join(", ", without, key, released, cursor(cells));
    }

    private static String cursor(com.jediterm.terminal.ui.TerminalPanel cells) {
        int type = cells.getCursor().getType();
        return type == Cursor.HAND_CURSOR ? "hand" : type == Cursor.TEXT_CURSOR ? "text" : "cursor " + type;
    }

    /** Where the mouse is over the link to {@code target}. */
    private static Point find(com.jediterm.terminal.ui.TerminalPanel cells, String target) {
        for (int y = 3; y < cells.getHeight(); y += 6) {
            for (int x = 3; x < cells.getWidth(); x += 6) {
                Point p = new Point(x, y);
                cells.dispatchEvent(event(cells, MouseEvent.MOUSE_MOVED, p, 0, 0));
                if (cells.getToolTipText() != null && cells.getToolTipText().endsWith(target)) {
                    return p;
                }
            }
        }
        return null;
    }

    private static MouseEvent event(com.jediterm.terminal.ui.TerminalPanel cells, int id, Point p, int modifiers, int button) {
        return new MouseEvent(cells, id, System.currentTimeMillis(), modifiers, p.x, p.y, button == 0 ? 0 : 1, false, button);
    }
}
