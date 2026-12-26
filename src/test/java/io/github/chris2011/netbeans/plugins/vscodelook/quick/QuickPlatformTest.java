package io.github.chris2011.netbeans.plugins.vscodelook.quick;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** What the Quick Editor's program is made of. The editor in it is looked at in the E2E test ({@link QuickEditorProbe}). */
public class QuickPlatformTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void onlyTheSettingsOfTheOpenedLanguage() {
        for (String used : new String[] {"Editors", ".nbattrs", "Editors/FontsColors", "Editors/Preferences/a.xml", "Editors/text",
            "Editors/text/x-java", "Editors/text/x-java/FontsColors", "VSCodeLook/settings.json"}) {
            assertTrue(used, QuickPlatform.Config.uses(used, "text/x-java"));
        }
        for (String other : new String[] {"Modules", "Services", "Editors/application", "Editors/text/html", "Editors/AnnotationTypes"}) {
            assertFalse(other, QuickPlatform.Config.uses(other, "text/x-java"));
        }
    }

    @Test
    public void types() {
        assertEquals("text/plain", QuickPlatform.mimeType("notes.xyz"));
        if (QuickPlatform.mimeType("A.java").equals("text/x-java")) { // else no grammars for this machine
            assertEquals("text/javascript", QuickPlatform.mimeType("a.mjs"));
            assertEquals("text/x-c++", QuickPlatform.mimeType("a.hpp"));
        }
    }

    /** The copy of the plugin registers nothing of what it does in the IDE. */
    @Test
    public void copyOfThePlugin() throws Exception {
        Path jar = folder.getRoot().toPath().resolve("plugin.jar");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            for (String name : new String[] {"META-INF/MANIFEST.MF", "META-INF/generated-layer.xml", "META-INF/services/x.Y", "a/B.class"}) {
                out.putNextEntry(new ZipEntry(name));
                out.write(name.getBytes(StandardCharsets.UTF_8));
            }
        }
        Path copy = folder.getRoot().toPath().resolve("copy.jar");
        QuickEditorSetup.copyPlugin(jar.toFile(), copy);
        try (ZipFile f = new ZipFile(copy.toFile())) {
            assertNotNull(f.getEntry("a/B.class"));
            assertNull(f.getEntry("META-INF/MANIFEST.MF"));
            assertNull(f.getEntry("META-INF/services/x.Y"));
            String layer = new String(f.getInputStream(f.getEntry("META-INF/generated-layer.xml")).readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(layer, layer.contains("QuickCompletion"));
            String service = new String(f.getInputStream(f.getEntry("META-INF/services/org.openide.filesystems.FileSystem")).readAllBytes(),
                    StandardCharsets.UTF_8);
            assertNotNull(Class.forName(service));
        }
    }
}
