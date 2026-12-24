package io.github.chris2011.netbeans.plugins.vscodelook.terminal;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Windows;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.json.simple.JSONValue;
import org.openide.modules.Places;

/**
 * The terminals of every window over a restart (SPEC.md 2zf), as VS Code's persistent sessions: groups, names, shells,
 * folders and the last lines of output. The shells themselves end with the IDE; new ones start in their place. Kept in
 * the user directory ({@code var/vscodelook/terminals.json}), not in settings.json: output may hold anything.
 */
public final class TerminalStore {

    /** Option: terminals come back after a restart; off: nothing is kept. */
    static final String RESTORE = "terminal.restore";
    static final String MAIN = "main";
    private static final Logger LOG = Logger.getLogger(TerminalStore.class.getName());

    /** Panels in use by window: {@link #MAIN} or the mode of a project window. */
    private static final Map<String, TerminalPanel> PANELS = new HashMap<>();
    /** What is in the file, by window; null until read. A window not open yet keeps its entry. */
    private static Map<String, Object> states;

    private TerminalStore() {
    }

    private static File file() {
        File user = Places.getUserDirectory();
        return user == null ? null : new File(user, "var/vscodelook/terminals.json");
    }

    private static Map<String, Object> states() {
        if (states == null) {
            states = new HashMap<>();
            File f = file();
            if (f != null && f.isFile() && Settings.prefs().getBoolean(RESTORE, true)) {
                try {
                    Object read = JSONValue.parse(Files.readString(f.toPath()));
                    if (read instanceof Map) {
                        ((Map<?, ?>) read).forEach((k, v) -> states.put(String.valueOf(k), v));
                    }
                } catch (IOException ex) {
                    LOG.log(Level.INFO, "Terminals of the last session not readable", ex);
                }
            }
        }
        return states;
    }

    /** At the start: the main window's terminals, if there were any. Call on the EDT. */
    public static void restoreMain() {
        boolean any;
        synchronized (TerminalStore.class) {
            any = states().containsKey(MAIN);
        }
        if (any) {
            Windows.finder.apply(TerminalWindow.ID); // makes the window, which asks for them
        }
    }

    /** {@code panel} is the one of {@code window} from now on; it gets the window's terminals of the last session. */
    public static synchronized void attach(String window, TerminalPanel panel) {
        PANELS.put(window, panel);
        Object state = states().get(window);
        if (state instanceof Map) {
            panel.restore((Map<?, ?>) state);
        }
    }

    /** The window was closed for good. */
    public static synchronized void forget(String window) {
        PANELS.remove(window);
        states().remove(window);
        write();
    }

    /** The terminals of {@code panel} changed. */
    static synchronized void save(TerminalPanel panel) {
        PANELS.forEach((window, p) -> {
            if (p == panel) {
                put(window, p);
            }
        });
        write();
    }

    private static void put(String window, TerminalPanel panel) {
        if (panel.isRestoring()) {
            return; // the entry still has more than the panel
        }
        if (panel.groups.isEmpty()) {
            states().remove(window);
        } else {
            states().put(window, panel.state());
        }
    }

    /** IDE exit: keeps the terminals with their output, then ends the shells. */
    public static synchronized void end() {
        PANELS.forEach(TerminalStore::put);
        write();
        new ArrayList<>(PANELS.values()).forEach(TerminalPanel::killAll);
    }

    private static void write() {
        File f = file();
        if (f == null) {
            return;
        }
        try {
            if (states().isEmpty() || !Settings.prefs().getBoolean(RESTORE, true)) {
                Files.deleteIfExists(f.toPath());
            } else {
                Files.createDirectories(f.getParentFile().toPath());
                Files.writeString(f.toPath(), JSONValue.toJSONString(states()));
            }
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "Cannot write " + f, ex);
        }
    }

    /** The list {@code o} is, else an empty one. */
    static List<?> list(Object o) {
        return o instanceof List ? (List<?>) o : List.of();
    }
}
