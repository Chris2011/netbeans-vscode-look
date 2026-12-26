package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.quick.QuickEditorSetup;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.io.File;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import org.openide.filesystems.FileObject;
import org.openide.modules.Places;
import org.openide.windows.TopComponent;

/** The option of the Quick Editor, and its program while the IDE runs. */
final class QuickEditorSteps extends E2ESupport {

    /** The registry is that of the test: without the property the step would add the editor for the user. */
    Boolean opensInTheRunningIde() throws Exception {
        if (System.getProperty("vscodelook.quick.classes") == null) {
            return null;
        }
        Path dir = Places.getUserDirectory().toPath().resolve("vscodelook-quick");
        Settings.prefs().putBoolean(QuickEditorSetup.KEY, true);
        try {
            if (!waitFor(() -> Files.isRegularFile(dir.resolve("register.reg")))) {
                throw new AssertionError("not set up: " + dir);
            }
            give(dir);
        } finally {
            Settings.prefs().putBoolean(QuickEditorSetup.KEY, false);
        }
        return waitFor(() -> !Files.exists(dir));
    }

    /**
     * The program by itself, as without a running IDE: with the settings of this one, but not its folder, which is locked.
     * {@link QuickEditorProbe} looks at it from inside; report and pictures stay in "quick-probe" beside the user directory.
     */
    Boolean isTheEditorOfTheIde() throws Exception {
        if (!org.openide.util.BaseUtilities.isWindows()) {
            return null;
        }
        Path userdir = Places.getUserDirectory().toPath();
        Path out = userdir.resolveSibling("quick-probe");
        Path settings = Files.createDirectories(out.resolve("userdir/config"));
        for (String name : new String[] {".nbattrs", "Editors", "LookAndFeel", "VSCodeLook"}) {
            copy(userdir.resolve("config").resolve(name), settings.resolve(name));
        }
        List<String> command = QuickEditorSetup.prepare(out);
        Path args = Path.of(command.get(1).substring(1));
        Charset charset = Charset.forName(System.getProperty("native.encoding"));
        String text = Files.readString(args, charset)
                .replaceFirst("(-Dvscodelook\\.quick\\.userdir=)[^\"]*", Matcher.quoteReplacement("-Dvscodelook.quick.userdir="
                        + out.resolve("userdir").toString().replace("\\", "\\\\")))
                .replace(".QuickEditor\"", ".QuickEditorProbe\"");
        Files.writeString(out.resolve("probe.args"), text, charset);
        for (int i = 0; i < 2; i++) { // the first start writes the archive of classes the second one uses
            Path file = Files.writeString(out.resolve("Probe.java"), PROBE);
            Process p = new ProcessBuilder(command.get(0), "@" + out.resolve("probe.args"), file.toString(), out.toString())
                    .redirectErrorStream(true).redirectOutput(out.resolve("program.log").toFile()).start();
            boolean ended = p.waitFor(90, TimeUnit.SECONDS);
            p.destroy();
            String report = Files.exists(out.resolve("probe.txt")) ? Files.readString(out.resolve("probe.txt")) : "no report";
            java.util.logging.Logger.getLogger(QuickEditorSteps.class.getName()).info("Quick Editor by itself:\n" + report);
            if (!ended || p.exitValue() != 0) {
                throw new AssertionError("start " + (i + 1) + ", ended=" + ended + "\n" + report);
            }
        }
        return true;
    }

    private static final String PROBE = "import java.util.List;\n\n/**\n * A box.\n */\npublic class Probe {\n    int baseSize = 12;\n"
            + "    // its name\n    String name = \"box\";\n\n    int size(List<String> parts) {\n        if (parts.isEmpty()) {\n"
            + "            return bas;\n        }\n        return name.length();\n    }\n}\n";

    private static void copy(Path from, Path to) throws java.io.IOException {
        if (!Files.exists(from)) {
            return;
        }
        try (java.util.stream.Stream<Path> all = Files.walk(from)) {
            for (Path p : (Iterable<Path>) all::iterator) {
                Path target = to.resolve(from.relativize(p).toString());
                if (!Files.isDirectory(target)) {
                    Files.copy(p, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private void give(Path dir) throws Exception {
        Path file = Files.createTempFile("quick", ".java");
        Files.writeString(file, "class Quick {\n}\n");
        List<String> command = new java.util.ArrayList<>(QuickEditorSetup.prepare(dir));
        command.add(file.toString());
        long start = System.currentTimeMillis();
        Process p = new ProcessBuilder(command).redirectErrorStream(true)
                .redirectOutput(new File(dir.toFile(), "e2e.log")).start();
        boolean opened = waitFor(() -> TopComponent.getRegistry().getOpened().stream()
                .map(t -> t.getLookup().lookup(FileObject.class))
                .anyMatch(f -> f != null && f.getNameExt().equals(file.getFileName().toString())));
        boolean front = waitFor(() -> {
            TopComponent t = TopComponent.getRegistry().getActivated();
            FileObject f = t == null ? null : t.getLookup().lookup(FileObject.class);
            return f != null && f.getNameExt().equals(file.getFileName().toString());
        });
        java.util.logging.Logger.getLogger(QuickEditorSteps.class.getName()).info("Quick Editor: file in the IDE after "
                + (System.currentTimeMillis() - start) + " ms");
        boolean ended = p.waitFor(15, TimeUnit.SECONDS); // no window of its own
        p.destroy();
        if (!opened || !front || !ended) {
            throw new AssertionError("opened=" + opened + " front=" + front + " ended=" + ended);
        }
    }
}
