package io.github.chris2011.netbeans.plugins.vscodelook.settings;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.prefs.AbstractPreferences;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;
import org.json.simple.parser.ParseException;
import org.openide.filesystems.FileChangeAdapter;
import org.openide.filesystems.FileEvent;
import org.openide.filesystems.FileLock;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.util.NbPreferences;
import org.openide.util.RequestProcessor;

/**
 * The module's preferences stored in {@code config/VSCodeLook/settings.json}, grouped by category (SPEC.md 2e.3):
 * <pre>{ "sideBar": { "multipleViews": false, ... }, "terminal": { "defaultProfile": "" }, "state": { ... } }</pre>
 * A {@link Preferences} like NetBeans' own, so getters, setters and change listeners work as before. Editing the
 * file by hand takes effect right away (listeners are told). Changes are written a moment later in the background:
 * dragging an edge stores its size with every step. The first start takes over the old NbPreferences values.
 */
public final class JsonPreferences extends AbstractPreferences {

    public static final String PATH = "VSCodeLook/settings.json";
    /** Installer state that stays in NetBeans' preferences. */
    private static final String THEME_VERSION = "themeVersion";
    private static final Logger LOG = Logger.getLogger(JsonPreferences.class.getName());
    private static JsonPreferences instance;

    private static final RequestProcessor RP = new RequestProcessor(JsonPreferences.class);
    private static final int SAVE_MS = 400;

    private final Map<String, String> values = new HashMap<>();
    /** Keys changed here and not in the file yet. Guarded by {@code lock}, as {@link #values}. */
    private final java.util.Set<String> unsaved = new java.util.HashSet<>();
    private final RequestProcessor.Task save = RP.create(this::write);
    /** The file as this wrote it: its own change event is no news. */
    private volatile String written;
    private volatile boolean loading;
    /** The file the change listener is on; the file may be deleted and created again. */
    private FileObject listened;
    private final FileChangeAdapter onChange = new FileChangeAdapter() {
        @Override
        public void fileChanged(FileEvent fe) {
            reload();
        }
    };

    private JsonPreferences() {
        super(null, "");
    }

    public static synchronized JsonPreferences get() {
        if (instance == null) {
            instance = new JsonPreferences();
            instance.start();
        }
        return instance;
    }

    /** Forget the instance (tests that replace the config folder). */
    public static synchronized void reset() {
        instance = null;
    }

    private void start() {
        FileObject file = FileUtil.getConfigFile(PATH);
        if (file == null) {
            migrate();
            write();
        } else {
            values.putAll(read(file));
        }
        listen(FileUtil.getConfigFile(PATH));
    }

    private synchronized void listen(FileObject f) {
        if (f != null && f != listened) {
            if (listened != null) {
                listened.removeFileChangeListener(onChange);
            }
            f.addFileChangeListener(onChange);
            listened = f;
        }
    }

    /** The settings file, created if missing. */
    public FileObject file() {
        if (FileUtil.getConfigFile(PATH) == null) {
            write();
        }
        flush();
        FileObject f = FileUtil.getConfigFile(PATH);
        listen(f);
        return f;
    }

    /** Values from NbPreferences (before settings.json existed) move here once. */
    private void migrate() {
        Preferences old = NbPreferences.forModule(JsonPreferences.class);
        try {
            for (String key : old.keys()) {
                if (!THEME_VERSION.equals(key)) {
                    values.put(key, old.get(key, null));
                    old.remove(key);
                }
            }
        } catch (BackingStoreException ex) {
            LOG.log(Level.INFO, "Old preferences not readable", ex);
        }
    }

    // ---- file format --------------------------------------------------------------------------------

    /** Preference keys and values of a settings.json text; unknown categories keep "category.name" as key. */
    public static Map<String, String> parse(String json) throws ParseException {
        Map<String, String> out = new HashMap<>();
        Object root = new JSONParser().parse(json);
        if (!(root instanceof JSONObject)) {
            return out;
        }
        for (Object e : ((JSONObject) root).entrySet()) {
            Map.Entry<?, ?> cat = (Map.Entry<?, ?>) e;
            if (!(cat.getValue() instanceof JSONObject)) {
                continue;
            }
            String category = String.valueOf(cat.getKey());
            for (Object o : ((JSONObject) cat.getValue()).entrySet()) {
                Map.Entry<?, ?> item = (Map.Entry<?, ?>) o;
                if (item.getValue() == null) {
                    continue;
                }
                String name = String.valueOf(item.getKey());
                SettingDef def = SettingsRegistry.byName(category, name);
                String key = def != null ? def.key
                        : SettingsRegistry.STATE.equals(category) ? name : category + "." + name;
                out.put(key, String.valueOf(item.getValue()));
            }
        }
        if ("false".equals(out.remove("titleBar.burgerMenu"))) { // until 2026-12: only the burger or all menus
            out.putIfAbsent(Settings.MENU, Settings.MENU_FULL);
        }
        return out;
    }

    /** settings.json text: each category with all its settings (current or default value), then the UI state. */
    public static String format(Map<String, String> values) {
        StringBuilder sb = new StringBuilder("{\n");
        boolean firstCategory = true;
        for (String category : SettingsRegistry.CATEGORIES.keySet()) {
            sb.append(firstCategory ? "" : ",\n").append("  ").append(quote(category)).append(": {\n");
            firstCategory = false;
            boolean first = true;
            for (SettingDef d : SettingsRegistry.inCategory(category)) {
                String v = values.getOrDefault(d.key, d.defaultValue);
                sb.append(first ? "" : ",\n").append("    ").append(quote(d.name)).append(": ")
                        .append(d.type == SettingDef.Type.BOOLEAN ? String.valueOf(Boolean.parseBoolean(v)) : quote(v));
                first = false;
            }
            sb.append("\n  }");
        }
        Map<String, String> state = new TreeMap<>();
        values.forEach((k, v) -> {
            if (SettingsRegistry.byKey(k) == null) {
                state.put(k, v);
            }
        });
        sb.append(",\n  ").append(quote(SettingsRegistry.STATE)).append(": {");
        boolean first = true;
        for (Map.Entry<String, String> e : state.entrySet()) {
            sb.append(first ? "\n" : ",\n").append("    ").append(quote(e.getKey())).append(": ").append(quote(e.getValue()));
            first = false;
        }
        sb.append(state.isEmpty() ? "}" : "\n  }").append("\n}\n");
        return sb.toString();
    }

    private static String quote(String s) {
        return "\"" + JSONObject.escape(s) + "\"";
    }

    private Map<String, String> read(FileObject file) {
        try {
            return parse(file.asText(StandardCharsets.UTF_8.name()));
        } catch (IOException | ParseException ex) {
            LOG.log(Level.INFO, "settings.json not readable, keeping the last values: " + ex.getMessage());
            return new HashMap<>(values);
        }
    }

    private synchronized void write() {
        String text;
        synchronized (lock) {
            unsaved.clear();
            text = format(values);
        }
        written = text;
        try {
            FileObject f = FileUtil.getConfigFile(PATH);
            if (f == null) {
                f = FileUtil.createData(FileUtil.getConfigRoot(), PATH);
                listen(f);
            } else if (text.equals(f.asText(StandardCharsets.UTF_8.name()))) {
                return;
            }
            FileLock lock = f.lock();
            try (OutputStream out = f.getOutputStream(lock)) {
                out.write(text.getBytes(StandardCharsets.UTF_8));
            } finally {
                lock.releaseLock();
            }
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "Cannot write " + PATH, ex);
        }
    }

    /** The file changed (edited by hand or by another write): take over the differences and tell the listeners. */
    void reload() {
        FileObject f = FileUtil.getConfigFile(PATH);
        if (f == null) {
            return;
        }
        try {
            if (f.asText(StandardCharsets.UTF_8.name()).equals(written)) {
                return;
            }
        } catch (IOException ex) {
            return; // gone again
        }
        Map<String, String> now = read(f);
        Map<String, String> before;
        synchronized (lock) {
            before = new HashMap<>(values);
            for (String k : unsaved) { // newer than the file
                now.remove(k);
                before.remove(k);
            }
        }
        loading = true;
        try {
            now.forEach((k, v) -> {
                if (!v.equals(before.get(k))) {
                    put(k, v);
                }
            });
            for (String k : before.keySet()) {
                if (!now.containsKey(k)) {
                    remove(k);
                }
            }
        } finally {
            loading = false;
        }
    }

    // ---- AbstractPreferences ------------------------------------------------------------------------

    @Override
    protected void putSpi(String key, String value) {
        values.put(key, value);
        if (!loading) {
            unsaved.add(key);
            save.schedule(SAVE_MS);
        }
    }

    @Override
    protected String getSpi(String key) {
        return values.get(key);
    }

    @Override
    protected void removeSpi(String key) {
        if (values.remove(key) != null && !loading) {
            unsaved.add(key);
            save.schedule(SAVE_MS);
        }
    }

    @Override
    protected void removeNodeSpi() throws BackingStoreException {
        throw new BackingStoreException("settings.json has no child nodes");
    }

    @Override
    protected String[] keysSpi() {
        return values.keySet().toArray(new String[0]);
    }

    @Override
    protected String[] childrenNamesSpi() {
        return new String[0];
    }

    @Override
    protected AbstractPreferences childSpi(String name) {
        throw new UnsupportedOperationException("settings.json has no child nodes");
    }

    @Override
    protected void syncSpi() {
        reload();
    }

    /** Writes what is not in the file yet (IDE exit, the file is about to be read). */
    @Override
    public void flush() {
        boolean pending;
        synchronized (lock) {
            pending = !unsaved.isEmpty();
        }
        if (pending) {
            save.cancel();
            write();
        }
    }

    @Override
    protected void flushSpi() {
        // see flush()
    }
}
