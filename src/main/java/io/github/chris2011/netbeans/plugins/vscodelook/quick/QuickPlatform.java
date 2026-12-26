package io.github.chris2011.netbeans.plugins.vscodelook.quick;

import io.github.chris2011.netbeans.plugins.vscodelook.structure.Grammars;
import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.beans.PropertyVetoException;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.prefs.AbstractPreferences;
import java.util.prefs.Preferences;
import org.netbeans.api.editor.mimelookup.MimeLookup;
import org.netbeans.api.editor.settings.FontColorSettings;
import org.netbeans.api.editor.settings.KeyBindingSettings;
import org.openide.filesystems.LocalFileSystem;
import org.openide.util.NbPreferences;

/** What the IDE gives its editor and nobody else does in the program of the Quick Editor. */
final class QuickPlatform {

    private QuickPlatform() {
    }

    /** NetBeans' addresses of files in its modules: icons, and the DTDs of its settings. */
    static void setUpAddresses() {
        URL.setURLStreamHandlerFactory(protocol -> !protocol.startsWith("nbres") ? null : new URLStreamHandler() {
            @Override
            protected URLConnection openConnection(URL u) throws IOException {
                String name = u.getPath().replaceFirst("^/+", "");
                URL found = QuickPlatform.class.getClassLoader().getResource(name);
                if (found == null) {
                    throw new FileNotFoundException(name);
                }
                return found.openConnection();
            }
        });
    }

    /** The type the IDE knows the file by: its fonts, colors and tab sizes are those of the user for this language. */
    static String mimeType(String fileName) {
        String grammar = Grammars.of(fileName);
        if (grammar == null) {
            return "text/plain";
        }
        switch (grammar) {
            case "javascript": case "typescript": case "html": case "css": case "scss":
                return "text/" + grammar;
            case "tsx":
                return "text/typescript";
            case "cpp":
                return "text/x-c++";
            case "c_sharp":
                return "text/x-csharp";
            case "php":
                return "text/x-php5";
            case "bash":
                return "text/sh";
            default:
                return "text/x-" + grammar;
        }
    }

    /** Of the file that is opened. */
    private static volatile String opened = "";

    /**
     * Loads what the editor needs from the modules and the settings, which takes half of the start, while the event thread
     * makes the window.
     */
    static void warmUp(String fileName) {
        String type = mimeType(fileName);
        opened = type;
        new Thread(() -> Font.decode(System.getProperty(QuickEditor.FONT)).getLineMetrics("a", new FontRenderContext(null, true, true)),
                "font").start(); // the first font by name takes long: Java looks at all there are
        MimeLookup.getLookup(type).lookup(FontColorSettings.class).getFontColors("default");
        MimeLookup.getLookup(type).lookup(KeyBindingSettings.class).getKeyBindings();
    }

    /** The settings of the user in the IDE, only to read: fonts, colors, keys, tab sizes. Changes stay in memory. */
    public static final class Config extends LocalFileSystem {

        private static final Set<String> SETTINGS = Set.of("FontsColors", "Keybindings", "Preferences", "Macros", ".nbattrs");

        public Config() throws IOException, PropertyVetoException {
            setRootDirectory(new File(System.getProperty(QuickEditor.USERDIR), "config"));
            setReadOnly(true);
        }

        /** Without the settings of all other languages: the editor would read them, too, a second for some hundred files. */
        @Override
        protected String[] children(String folder) {
            String[] all = super.children(folder);
            return all == null ? null : Arrays.stream(all)
                    .filter(n -> uses(folder.isEmpty() ? n : folder + "/" + n, opened)).toArray(String[]::new);
        }

        static boolean uses(String path, String mimeType) {
            String[] p = path.split("/");
            if (!Set.of("Editors", "VSCodeLook", ".nbattrs").contains(p[0])) {
                return false;
            }
            if (p.length == 1 || !p[0].equals("Editors") || SETTINGS.contains(p[1])) {
                return true;
            }
            String[] type = mimeType.split("/");
            return p[1].equals(type[0]) && (p.length == 2 || p[2].equals(type[1]) || p[2].equals(".nbattrs"));
        }
    }

    /** In memory: without it NetBeans' modules would write to the registry of Windows. */
    public static final class MemoryPreferences implements NbPreferences.Provider {

        private final Preferences root = new Node(null, "");

        @Override
        public Preferences preferencesForModule(Class cls) {
            return root.node(cls.getPackageName().replace('.', '/'));
        }

        @Override
        public Preferences preferencesRoot() {
            return root;
        }
    }

    private static final class Node extends AbstractPreferences {

        private final Map<String, String> values = new HashMap<>();

        Node(AbstractPreferences parent, String name) {
            super(parent, name);
        }

        @Override
        protected void putSpi(String key, String value) {
            values.put(key, value);
        }

        @Override
        protected String getSpi(String key) {
            return values.get(key);
        }

        @Override
        protected void removeSpi(String key) {
            values.remove(key);
        }

        @Override
        protected void removeNodeSpi() {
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
            return new Node(this, name);
        }

        @Override
        protected void syncSpi() {
        }

        @Override
        protected void flushSpi() {
        }
    }
}
