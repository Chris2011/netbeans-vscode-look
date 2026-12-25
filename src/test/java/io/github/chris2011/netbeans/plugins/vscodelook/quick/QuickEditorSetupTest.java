package io.github.chris2011.netbeans.plugins.vscodelook.quick;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.openide.util.BaseUtilities;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** The entries in the registry, below a key of the test. */
public class QuickEditorSetupTest {

    private static final String ROOT = "HKEY_CURRENT_USER\\Software\\VSCodeLookTest";
    private static final List<String> COMMAND = List.of("C:\\Program Files\\j\\javaw.exe", "@C:\\Users\\J\u00FCrgen X\\editor.args");

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private static String reg(String... args) throws Exception {
        List<String> command = new java.util.ArrayList<>(List.of("reg"));
        command.addAll(List.of(args));
        Process p = new ProcessBuilder(command).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.ISO_8859_1);
        return p.waitFor() == 0 ? out : null;
    }

    @Test
    public void addedAndRemoved() throws Exception {
        Assume.assumeTrue(BaseUtilities.isWindows());
        Path dir = folder.newFolder("quick").toPath();
        String home = System.getProperty("netbeans.home");
        System.setProperty("netbeans.home", "C:\\nb\\platform");
        try {
            QuickEditorSetup.register(dir, ROOT, COMMAND);
            String command = reg("query", ROOT + "\\VSCodeLook.QuickEditor\\shell\\open\\command", "/ve");
            assertTrue(command, command.contains("\"C:\\Program Files\\j\\javaw.exe\" \"@C:\\Users\\J")
                    && command.contains(" X\\editor.args\" \"%1\""));
            assertTrue(reg("query", ROOT + "\\*\\shell\\VSCodeLook.QuickEditor\\command", "/ve").contains("%1"));
            assertTrue(reg("query", ROOT + "\\.java\\OpenWithProgids").contains("VSCodeLook.QuickEditor"));

            QuickEditorSetup.remove(dir, ROOT);
            assertEquals(null, reg("query", ROOT + "\\VSCodeLook.QuickEditor"));
            assertFalse(reg("query", ROOT, "/s").contains("QuickEditor"));
            assertFalse(Files.exists(dir));
        } finally {
            reg("delete", ROOT, "/f");
            if (home == null) {
                System.clearProperty("netbeans.home");
            } else {
                System.setProperty("netbeans.home", home);
            }
        }
    }
}
