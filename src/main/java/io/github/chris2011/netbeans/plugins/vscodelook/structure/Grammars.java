package io.github.chris2011.netbeans.plugins.vscodelook.structure;

import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import io.github.treesitter.ktreesitter.Language;
import io.github.treesitter.ktreesitter.Query;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.zip.CRC32;
import org.openide.modules.Places;

/**
 * The tree-sitter grammars of the plugin (built from the official repositories, see grammars/grammars.txt) and what is
 * looked for in each language (queries/*.scm). A new language needs a library, a query and its file names here.
 */
public final class Grammars {

    /** System property of the Quick Editor: its folder. */
    public static final String QUICK_DIR = "vscodelook.quick.dir";


    private static final Logger LOG = Logger.getLogger(Grammars.class.getName());

    /** File extension, or the whole name of a file without one, to the grammar. */
    private static final Map<String, String> FILES = new HashMap<>();

    static {
        files("java", "java");
        files("javascript", "js", "mjs", "cjs", "jsx");
        files("typescript", "ts", "mts", "cts");
        files("tsx", "tsx");
        files("html", "html", "htm", "xhtml");
        files("css", "css");
        files("scss", "scss", "less"); // near enough for rules and mixins
        files("json", "json", "jsonc", "webmanifest");
        files("php", "php", "phtml", "php5");
        files("python", "py", "pyi", "pyw");
        files("c", "c");
        files("cpp", "cpp", "cc", "cxx", "h", "hpp", "hh", "hxx"); // .h may be C: C++ reads it, too
        files("c_sharp", "cs");
        files("rust", "rs");
        files("go", "go");
        files("ruby", "rb", "rake", "gemspec", "rakefile", "gemfile");
        files("bash", "sh", "bash");
        files("scala", "scala", "sc", "sbt");
        files("kotlin", "kt", "kts");
        files("lua", "lua");
        files("objc", "m", "mm");
        files("yaml", "yaml", "yml");
        files("toml", "toml");
        files("hcl", "hcl", "tf", "tfvars");
        files("xml", "xml", "xsd", "xsl", "xslt", "wsdl", "svg", "fxml");
        files("markdown", "md", "markdown");
        files("make", "mk", "makefile", "gnumakefile");
        files("vue", "vue");
        files("svelte", "svelte");
    }

    private static void files(String grammar, String... names) {
        for (String n : names) {
            FILES.put(n, grammar);
        }
    }

    private static final String PLATFORM = platform();
    private static final Map<String, Grammar> LOADED = new HashMap<>();

    private Grammars() {
    }

    /** A language ready to be parsed. */
    static final class Grammar {
        /** Held for good: JNA unloads a library nobody refers to, and the language lies in its memory. */
        private final NativeLibrary library;
        final Language language;
        final Query query;
        /** Other languages lie in its files: a script in HTML. */
        final boolean injects;
        /** What {@link SyntaxColors} knows about each symbol of the language, 0: not asked yet. */
        final byte[] colors = new byte[1 << 16];

        Grammar(NativeLibrary library, Language language, String query) {
            this.library = library;
            this.language = language;
            this.query = new Query(language, query);
            this.injects = query.contains("@inject.");
        }
    }

    /** The grammar for a file name; null: none, or none for this machine. Only looks at the name. */
    public static String of(String fileName) {
        String n = fileName.toLowerCase(Locale.ROOT);
        String grammar = FILES.get(n.substring(n.lastIndexOf('.') + 1));
        return grammar != null && Grammars.class.getResource(library(grammar)) != null ? grammar : null;
    }

    /** The file extensions there is a grammar for. */
    public static java.util.Set<String> extensions() {
        java.util.Set<String> all = new java.util.TreeSet<>(FILES.keySet());
        all.removeIf(n -> n.endsWith("file")); // whole names: makefile
        return all;
    }

    static Iterable<String> all() {
        return new java.util.TreeSet<>(FILES.values());
    }

    private static String platform() {
        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        String arch = System.getProperty("os.arch").toLowerCase(Locale.ROOT);
        return (os.contains("windows") ? "windows" : os.contains("mac") ? "macos" : "linux")
                + (arch.contains("aarch64") || arch.contains("arm64") ? "-aarch64" : "-x64");
    }

    private static String library(String grammar) {
        return "grammars/" + PLATFORM + "/" + grammar
                + (PLATFORM.startsWith("windows") ? ".dll" : PLATFORM.startsWith("macos") ? ".dylib" : ".so");
    }

    /** Loads a grammar once; null when that failed. Not on the EDT. */
    static synchronized Grammar load(String grammar) {
        if (!LOADED.containsKey(grammar)) {
            Grammar g = null;
            try {
                NativeLibrary library = NativeLibrary.getInstance(unpack(grammar).getPath());
                Pointer p = library.getFunction("tree_sitter_" + grammar).invokePointer(new Object[0]);
                Language language = new Language(Pointer.nativeValue(p));
                g = new Grammar(library, language, query(grammar));
            } catch (IOException | RuntimeException | LinkageError ex) {
                LOG.log(Level.WARNING, "Grammar " + grammar + " cannot be used", ex);
            }
            LOADED.put(grammar, g);
        }
        return LOADED.get(grammar);
    }

    private static String query(String grammar) throws IOException {
        try (InputStream in = Grammars.class.getResourceAsStream("queries/" + (grammar.equals("tsx") ? "typescript" : grammar) + ".scm")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** The system loads libraries only from files: one in NetBeans' cache, with a new name for each version. */
    private static File unpack(String grammar) throws IOException {
        byte[] bytes;
        try (InputStream in = Grammars.class.getResourceAsStream(library(grammar))) {
            bytes = in.readAllBytes();
        }
        CRC32 crc = new CRC32();
        crc.update(bytes);
        String quick = System.getProperty(QUICK_DIR); // the Quick Editor runs without NetBeans
        File dir = quick == null ? Places.getCacheSubdirectory("vscodelook-grammars") : new File(quick, "grammars");
        dir.mkdirs();
        String name = new File(library(grammar)).getName();
        File lib = new File(dir, Long.toHexString(crc.getValue()) + "-" + name);
        if (lib.length() != bytes.length) {
            Path part = Files.createTempFile(dir.toPath(), name, ".part");
            Files.write(part, bytes);
            Files.move(part, lib.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        return lib;
    }
}
