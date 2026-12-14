package io.github.chris2011.netbeans.plugins.vscodelook.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import org.junit.Test;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;

public class ThemeInstallerTest {

    private static final String LAF = "LookAndFeel/FlatLaf.properties";

    private static FileObject configWithOwnLaf() throws IOException {
        FileObject config = FileUtil.createMemoryFileSystem().getRoot();
        FileObject own = FileUtil.createData(config, LAF);
        try (OutputStream out = own.getOutputStream()) {
            out.write("@accentColor=#dd2222".getBytes(StandardCharsets.UTF_8));
        }
        return config;
    }

    @Test
    public void installWritesAllFilesWithColoringTypes() throws Exception {
        FileObject config = configWithOwnLaf();

        ThemeInstaller.install(config);

        assertTrue(config.getFileObject(LAF).asText("UTF-8").contains("[dark]@background"));
        for (String[] file : ThemeInstaller.FILES) {
            FileObject installed = config.getFileObject(file[0]);
            assertNotNull(file[0], installed);
            assertTrue(file[0], installed.getSize() > 0);
            assertEquals(file[0], file[1], installed.getAttribute("nbeditor-settings-ColoringType"));
        }
    }

    @Test
    public void installedOnlyWhileOurFileIsThere() throws Exception {
        FileObject config = configWithOwnLaf();
        assertFalse("the user's own file", ThemeInstaller.installed(config));
        ThemeInstaller.install(config);
        assertTrue(ThemeInstaller.installed(config));
        // NetBeans' FlatLaf options (or another tool) write their own file: we must install again
        try (OutputStream out = config.getFileObject(LAF).getOutputStream()) {
            out.write("@accentColor=#2675BF".getBytes(StandardCharsets.UTF_8));
        }
        assertFalse(ThemeInstaller.installed(config));
    }

    @Test
    public void restoreBringsBackOwnFilesAndDeletesTheRest() throws Exception {
        FileObject config = configWithOwnLaf();

        ThemeInstaller.install(config);
        ThemeInstaller.install(config); // a later version must not overwrite the saved original
        ThemeInstaller.restore(config);

        assertEquals("@accentColor=#dd2222", config.getFileObject(LAF).asText("UTF-8"));
        for (int i = 1; i < ThemeInstaller.FILES.length; i++) {
            assertNull(ThemeInstaller.FILES[i][0], config.getFileObject(ThemeInstaller.FILES[i][0]));
        }
        assertNull(config.getFileObject("VSCodeLook"));
    }

    @Test
    public void restoreWithoutInstallChangesNothing() throws Exception {
        FileObject config = configWithOwnLaf();

        ThemeInstaller.restore(config);

        assertEquals("@accentColor=#dd2222", config.getFileObject(LAF).asText("UTF-8"));
    }
}
