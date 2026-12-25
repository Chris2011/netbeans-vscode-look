package io.github.chris2011.netbeans.plugins.vscodelook.plugins;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class PendingPluginsTest {

    @Rule
    public final TemporaryFolder userdir = new TemporaryFolder();

    private File file(String name) throws Exception {
        File f = new File(userdir.getRoot(), name);
        f.getParentFile().mkdirs();
        Files.writeString(f.toPath(), "x");
        return f;
    }

    /** NetBeans' launcher does what is pending at a restart only without the "later" marks; closing the IDE keeps them. */
    @Test
    public void marksGoOnlyForARestart() throws Exception {
        File disable = file("update/deactivate/to_disable.txt");
        File[] later = {file("update/deactivate/deactivate_later.txt"), file("update/download/install_later.xml")};
        for (boolean restart : new boolean[] {false, true}) {
            if (restart) {
                file("var/restart");
            }
            PendingPlugins.applyOnRestart(userdir.getRoot());
            assertTrue(disable.exists());
            for (File f : later) {
                assertEquals(f.getName(), !restart, f.exists());
            }
        }
        PendingPlugins.applyOnRestart(userdir.getRoot()); // nothing pending
    }
}
