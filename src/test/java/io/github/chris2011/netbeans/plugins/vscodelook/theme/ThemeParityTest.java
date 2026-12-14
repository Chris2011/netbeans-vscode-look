package io.github.chris2011.netbeans.plugins.vscodelook.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.TreeSet;
import org.junit.Test;

/** The light theme must cover exactly the keys of the dark one, so a light/dark switch never mixes palettes. */
public class ThemeParityTest {

    private static String read(String path) throws Exception {
        try (InputStream in = ThemeInstaller.class.getResourceAsStream("/io/github/chris2011/netbeans/plugins/vscodelook/theme/" + path)) {
            assertNotNull(path, in);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static Set<String> keys(String text, String prefix) {
        Set<String> keys = new TreeSet<>();
        for (String line : text.split("\n")) {
            if (line.startsWith(prefix)) {
                keys.add(line.substring(prefix.length()).split("=", 2)[0].trim());
            }
        }
        return keys;
    }

    @Test
    public void everyDarkKeyHasALightKey() throws Exception {
        String laf = read("LookAndFeel/FlatLaf.properties");
        Set<String> dark = keys(laf, "[dark]");
        assertTrue(dark.size() > 300);
        assertEquals(dark, keys(laf, "[light]"));
        for (String line : laf.split("\n")) {
            String t = line.trim();
            assertTrue("every key is limited to dark or light: " + t,
                    t.isEmpty() || t.startsWith("#") || t.startsWith("[dark]") || t.startsWith("[light]"));
        }
    }

    @Test
    public void everyDarkEditorFileHasALightTwinWithTheSameEntries() throws Exception {
        for (String[] file : ThemeInstaller.FILES) {
            if (!file[0].contains("/FlatLafDark/")) {
                continue;
            }
            String dark = read(file[0]);
            String light = read(file[0].replace("/FlatLafDark/", "/FlatLafLight/"));
            assertEquals(file[0], dark.replaceAll("ff[0-9a-fA-F]{6}", "C"), light.replaceAll("ff[0-9a-fA-F]{6}", "C"));
        }
    }
}
