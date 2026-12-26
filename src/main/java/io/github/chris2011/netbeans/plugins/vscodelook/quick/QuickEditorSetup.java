package io.github.chris2011.netbeans.plugins.vscodelook.quick;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.structure.Grammars;
import java.awt.Font;
import java.beans.PropertyChangeListener;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.prefs.PreferenceChangeListener;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import javax.swing.UIManager;
import javax.swing.text.AttributeSet;
import javax.swing.text.StyleConstants;
import org.netbeans.api.editor.mimelookup.MimeLookup;
import org.netbeans.api.editor.settings.FontColorSettings;
import org.openide.filesystems.FileUtil;
import org.openide.modules.Dependency;
import org.openide.modules.InstalledFileLocator;
import org.openide.modules.ModuleInfo;
import org.openide.modules.Modules;
import org.openide.modules.Places;
import org.openide.util.BaseUtilities;
import org.openide.util.RequestProcessor;

/**
 * Puts the {@link QuickEditor} into the user directory and into "Open with" of Windows, for this user only, while its
 * option is on. It works with copies of the plugin's jars, an open one would keep the updater from replacing the plugin,
 * and with the editor modules of NetBeans where they are.
 */
public final class QuickEditorSetup {

    /** Option: the Quick Editor is registered. */
    public static final String KEY = "quickEditor";

    private static final Logger LOG = Logger.getLogger(QuickEditorSetup.class.getName());
    private static final RequestProcessor RP = new RequestProcessor(QuickEditorSetup.class);
    private static final String ID = "VSCodeLook.QuickEditor";
    /** Below HKEY_CURRENT_USER: needs no administrator. The property is for tests. */
    private static final String CLASSES = System.getProperty("vscodelook.quick.classes", "HKEY_CURRENT_USER\\Software\\Classes");
    private static final String ARGS = "editor.args";
    private static final String REG = "register.reg";
    /** The modules of NetBeans' editor and what this plugin's part of it uses; those they need come with them. */
    private static final List<String> MODULES = List.of("org.netbeans.modules.defaults", "org.netbeans.swing.laf.flatlaf",
            "org.netbeans.modules.editor", "org.netbeans.modules.editor.actions",
            "org.netbeans.modules.editor.bracesmatching", "org.netbeans.modules.editor.completion", "org.netbeans.modules.editor.fold.nbui",
            "org.netbeans.modules.editor.indent", "org.netbeans.modules.editor.mimelookup.impl", "org.netbeans.modules.editor.plain",
            "org.netbeans.modules.editor.search", "org.netbeans.modules.editor.settings.storage", "org.netbeans.libs.flatlaf",
            "org.netbeans.libs.jna", "org.netbeans.libs.json_simple", "org.netbeans.libs.jsvg", "org.openide.util.ui.svg");
    /** The IDE itself: some of the modules name it, the editor runs without. */
    private static final Set<String> IDE = Set.of("org.netbeans.core", "org.netbeans.core.startup", "org.netbeans.core.startup.base",
            "org.netbeans.bootstrap", "org.netbeans.modules.sampler", "org.netbeans.modules.keyring", "org.netbeans.modules.options.keymap",
            "org.netbeans.swing.plaf", "org.netbeans.swing.tabcontrol", "org.netbeans.libs.asm");

    private static final PreferenceChangeListener OPTION = e -> {
        if (KEY.equals(e.getKey())) {
            RP.post(QuickEditorSetup::update);
        }
    };
    private static final PropertyChangeListener LOOK = e -> {
        if ("lookAndFeel".equals(e.getPropertyName())) {
            RP.post(QuickEditorSetup::update);
        }
    };

    private QuickEditorSetup() {
    }

    /** The window of NetBeans is there. Everything else in the background, and only what changed. */
    public static void install() {
        if (!BaseUtilities.isWindows()) {
            return;
        }
        Settings.prefs().addPreferenceChangeListener(OPTION);
        UIManager.addPropertyChangeListener(LOOK);
        RP.post(() -> {
            update();
            ready(dir());
        });
    }

    /** The module goes: nothing may be left that starts it. */
    public static void uninstall() {
        Settings.prefs().removePreferenceChangeListener(OPTION);
        UIManager.removePropertyChangeListener(LOOK);
        if (BaseUtilities.isWindows()) {
            RP.post(() -> remove(dir(), CLASSES)).waitFinished();
        }
    }

    private static Path dir() {
        return Places.getUserDirectory().toPath().resolve("vscodelook-quick");
    }

    private static void ready(Path dir) {
        if (Files.isDirectory(dir)) {
            try {
                Files.writeString(dir.resolve(QuickEditor.READY), "");
            } catch (IOException ex) {
                LOG.log(Level.INFO, null, ex);
            }
        }
    }

    private static void update() {
        if (Settings.prefs().getBoolean(KEY, false)) {
            try {
                List<String> command = prepare(dir());
                register(dir(), CLASSES, command);
            } catch (IOException | RuntimeException ex) {
                LOG.log(Level.WARNING, "The Quick Editor could not be set up", ex);
            }
        } else {
            remove(dir(), CLASSES);
        }
    }

    // ---- files ------------------------------------------------------------------------------------------

    /** Copies what the editor needs into {@code dir} if it changed; the command that starts it, without the file. */
    public static List<String> prepare(Path dir) throws IOException {
        List<File> jars = new ArrayList<>();
        for (Class<?> c : new Class<?>[] {QuickEditor.class, io.github.treesitter.ktreesitter.Parser.class, kotlin.Unit.class}) {
            jars.add(jarOf(c));
        }
        boolean arm = System.getProperty("os.arch").equals("aarch64");
        List<File> libraries = new ArrayList<>();
        for (String name : new String[] {arm ? "aarch64/jnidispatch-nb.dll" : "amd64/jnidispatch-nb.dll",
            arm ? "flatlaf-windows-arm64.dll" : "flatlaf-windows-x86_64.dll", arm ? "aarch64/ktreesitter.dll" : "amd64/ktreesitter.dll"}) {
            File f = InstalledFileLocator.getDefault().locate("modules/lib/" + name, null, false);
            if (f != null) { // without: no colors, or FlatLaf unpacks its own
                libraries.add(f);
            }
        }
        List<File> all = new ArrayList<>(jars);
        all.addAll(libraries);
        List<File> modules = modules();
        CRC32 crc = new CRC32();
        for (List<File> files : List.of(all, modules)) { // the class archive is made for these modules, too
            for (File f : files) {
                crc.update((f + "|" + f.length() + "|" + f.lastModified() + "\n").getBytes(StandardCharsets.UTF_8));
            }
        }
        Path version = dir.resolve("app-" + Long.toHexString(crc.getValue()));
        if (!Files.isDirectory(version)) {
            Path part = Files.createDirectories(dir.resolve("part"));
            for (File f : all) {
                if (f == jars.get(0)) {
                    copyPlugin(f, part.resolve(f.getName()));
                } else {
                    Files.copy(f.toPath(), part.resolve(f.getName()), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
                }
            }
            Files.move(part, version);
        }
        try (java.nio.file.DirectoryStream<Path> old = Files.newDirectoryStream(dir, "app-*")) {
            for (Path p : old) {
                if (!p.equals(version)) { // stays when one of its editors is open: the next start tries again
                    delete(p);
                }
            }
        }
        StringBuilder path = new StringBuilder();
        for (File f : jars) {
            path.append(path.length() == 0 ? "" : ";").append(version.resolve(f.getName()));
        }
        for (File f : modules) {
            path.append(';').append(f);
        }
        File bin = new File(new File(System.getProperty("netbeans.home")).getParentFile(), "bin");
        String[] args = {
            // a quick start: classes from an archive the first run writes (JDK 19), light compiler
            "-XX:+IgnoreUnrecognizedVMOptions", "-XX:+AutoCreateSharedArchive", "-XX:SharedArchiveFile=" + version.resolve("classes.jsa"),
            "-XX:TieredStopAtLevel=1", "-XX:+UseSerialGC", "--enable-native-access=ALL-UNNAMED",
            "--add-opens=java.desktop/javax.swing.text=ALL-UNNAMED", // as netbeans.conf: the views of NetBeans' editor
            "-Djava.library.path=" + version, "-Djna.boot.library.path=" + version, "-Djna.boot.library.name=jnidispatch-nb",
            "-Djna.nounpack=true", "-Dflatlaf.nativeLibraryPath=" + version,
            "-D" + Grammars.QUICK_DIR + "=" + dir, "-D" + QuickEditor.USERDIR + "=" + Places.getUserDirectory(),
            "-D" + QuickEditor.NETBEANS + "=" + new File(bin, arm ? "netbeans.exe" : "netbeans64.exe"),
            "-D" + QuickEditor.DARK + "=" + Colors.isDark(), "-D" + QuickEditor.FONT + "=" + font(),
            "-cp", path.toString(), QuickEditor.class.getName()};
        StringBuilder text = new StringBuilder();
        for (String a : args) {
            text.append('"').append(a.replace("\\", "\\\\")).append("\"\n");
        }
        // the launcher reads it in the encoding of the system
        writeIfChanged(dir.resolve(ARGS), text.toString(), Charset.forName(System.getProperty("native.encoding", Charset.defaultCharset().name())));
        return List.of(new File(System.getProperty("java.home"), "bin\\javaw.exe").getPath(), "@" + dir.resolve(ARGS));
    }

    private static File jarOf(Class<?> c) {
        URL url = c.getProtectionDomain().getCodeSource().getLocation();
        URL jar = FileUtil.getArchiveFile(url);
        return BaseUtilities.toFile(URI.create((jar != null ? jar : url).toString()));
    }

    /** The font of the editors, as {@link Font#decode} reads it. */
    private static String font() {
        FontColorSettings colors = MimeLookup.getLookup("").lookup(FontColorSettings.class);
        AttributeSet a = colors == null ? null : colors.getFontColors("default");
        Object name = a == null ? null : a.getAttribute(StyleConstants.FontFamily);
        Object size = a == null ? null : a.getAttribute(StyleConstants.FontSize);
        return (name == null ? Font.MONOSPACED : name) + "-PLAIN-" + (size == null ? 14 : size);
    }

    /** The jars of {@link #MODULES} and of all modules they depend on. */
    private static List<File> modules() throws IOException {
        List<File> out = new ArrayList<>();
        Set<String> seen = new HashSet<>(IDE);
        Deque<String> open = new ArrayDeque<>(MODULES);
        while (!open.isEmpty()) {
            String name = open.poll();
            ModuleInfo module = seen.add(name) ? Modules.getDefault().findCodeNameBase(name) : null;
            if (module == null) {
                continue;
            }
            File jar = null;
            for (String folder : new String[] {"modules/", "lib/", "core/"}) {
                jar = jar != null ? jar : InstalledFileLocator.getDefault().locate(folder + name.replace('.', '-') + ".jar", name, false);
            }
            if (jar == null && MODULES.contains(name)) {
                throw new IOException("No jar of " + name);
            } else if (jar != null) {
                out.add(jar);
            }
            for (Dependency d : module.getDependencies()) {
                if (d.getType() == Dependency.TYPE_MODULE) {
                    open.add(d.getName().replaceFirst("[/\\[ ].*", ""));
                }
            }
        }
        return out;
    }

    /** The plugin without what it registers in the IDE, and with what it registers in the Quick Editor. */
    static void copyPlugin(File jar, Path copy) throws IOException {
        try (ZipFile in = new ZipFile(jar); ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(copy))) {
            for (Enumeration<? extends ZipEntry> all = in.entries(); all.hasMoreElements();) {
                ZipEntry e = all.nextElement();
                if (!e.isDirectory() && !e.getName().startsWith("META-INF/")) {
                    out.putNextEntry(new ZipEntry(e.getName()));
                    try (InputStream s = in.getInputStream(e)) {
                        s.transferTo(out);
                    }
                }
            }
            out.putNextEntry(new ZipEntry("META-INF/generated-layer.xml"));
            try (InputStream s = QuickEditorSetup.class.getResourceAsStream("layer.xml")) {
                s.transferTo(out);
            }
            out.putNextEntry(new ZipEntry("META-INF/services/org.openide.filesystems.FileSystem"));
            out.write(QuickPlatform.Config.class.getName().getBytes(StandardCharsets.UTF_8));
            out.putNextEntry(new ZipEntry("META-INF/services/org.openide.util.NbPreferences$Provider"));
            out.write(QuickPlatform.MemoryPreferences.class.getName().getBytes(StandardCharsets.UTF_8));
        }
    }

    private static boolean writeIfChanged(Path file, String text, Charset charset) throws IOException {
        byte[] bytes = text.getBytes(charset);
        if (Files.isRegularFile(file) && java.util.Arrays.equals(Files.readAllBytes(file), bytes)) {
            return false;
        }
        Files.write(file, bytes);
        return true;
    }

    private static void delete(Path dir) {
        try (java.util.stream.Stream<Path> s = Files.walk(dir)) {
            for (Path p : (Iterable<Path>) s.sorted(java.util.Comparator.reverseOrder())::iterator) {
                Files.deleteIfExists(p);
            }
        } catch (IOException ex) {
            LOG.log(Level.FINE, "in use: " + dir, ex);
        }
    }

    // ---- registry ---------------------------------------------------------------------------------------

    /** The file types it is offered for: those with colors, and other text. */
    static Set<String> extensions() {
        Set<String> all = new TreeSet<>(Grammars.extensions());
        all.addAll(List.of("txt", "log", "ini", "cfg", "conf", "properties", "csv", "sql", "gradle", "groovy", "bat", "cmd", "ps1",
                "env", "gitignore", "gitattributes", "editorconfig", "dockerfile"));
        return all;
    }

    /** Adds the editor below {@code classes}, once: the text of the last time lies in {@code dir}. */
    static void register(Path dir, String classes, List<String> command) throws IOException {
        String text = registration(classes, command, System.getProperty("netbeans.home"));
        if (writeIfChanged(dir.resolve(REG), text, StandardCharsets.UTF_16LE) && !importFile(dir.resolve(REG))) {
            Files.delete(dir.resolve(REG)); // the next start tries again
            throw new IOException("reg import failed");
        }
    }

    static String registration(String classes, List<String> command, String netbeansHome) {
        String run = quoted("\"" + command.get(0) + "\" \"" + command.get(1) + "\" \"%1\"");
        String icon = quoted(new File(new File(netbeansHome).getParentFile(), "bin\\netbeans64.exe") + ",0");
        StringBuilder s = new StringBuilder("\uFEFFWindows Registry Editor Version 5.00\r\n\r\n");
        key(s, classes + "\\" + ID, "@=\"NetBeans Quick Editor\"");
        key(s, classes + "\\" + ID + "\\Application", "\"ApplicationName\"=\"NetBeans Quick Editor\"", "\"ApplicationIcon\"=" + icon);
        key(s, classes + "\\" + ID + "\\DefaultIcon", "@=" + icon);
        key(s, classes + "\\" + ID + "\\shell\\open\\command", "@=" + run);
        key(s, classes + "\\*\\shell\\" + ID, "@=\"Open in NetBeans Quick Editor\"", "\"Icon\"=" + icon);
        key(s, classes + "\\*\\shell\\" + ID + "\\command", "@=" + run);
        for (String e : extensions()) {
            key(s, classes + "\\." + e + "\\OpenWithProgids", "\"" + ID + "\"=\"\"");
        }
        return s.toString();
    }

    private static void key(StringBuilder s, String key, String... values) {
        s.append('[').append(key).append("]\r\n").append(String.join("\r\n", values)).append("\r\n\r\n");
    }

    private static String quoted(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    /** Takes the editor out of the registry, if it is there, and deletes its folder. */
    static void remove(Path dir, String classes) {
        if (!Files.isDirectory(dir)) {
            return;
        }
        StringBuilder s = new StringBuilder("\uFEFFWindows Registry Editor Version 5.00\r\n\r\n");
        key(s, "-" + classes + "\\" + ID);
        key(s, "-" + classes + "\\*\\shell\\" + ID);
        for (String e : extensions()) {
            key(s, classes + "\\." + e + "\\OpenWithProgids", "\"" + ID + "\"=-");
        }
        try {
            Path file = dir.resolve(REG);
            Files.write(file, s.toString().getBytes(StandardCharsets.UTF_16LE));
            if (importFile(file)) {
                delete(dir);
            }
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "The Quick Editor could not be removed", ex);
        }
    }

    private static boolean importFile(Path file) throws IOException {
        Process p = new ProcessBuilder(System.getenv("SystemRoot") + "\\System32\\reg.exe", "import", file.toString())
                .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        try {
            if (p.waitFor(20, TimeUnit.SECONDS)) {
                return p.exitValue() == 0;
            }
            p.destroy();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
        return false;
    }
}
