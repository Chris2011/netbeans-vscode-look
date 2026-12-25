package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.quick.QuickEditorSetup;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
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
