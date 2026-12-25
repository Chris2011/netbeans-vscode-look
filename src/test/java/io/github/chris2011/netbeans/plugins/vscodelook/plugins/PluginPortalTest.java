package io.github.chris2011.netbeans.plugins.vscodelook.plugins;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.List;
import org.junit.Test;

public class PluginPortalTest {

    private static String row(int id, String name, String artifact, String downloads) {
        return "<h4 class=\"text-primary\"><a href=\"/catalogue/?id=" + id + "\">" + name + "</a></h4>\n<table role=\"presentation\">\n"
                + "<tr><td>GroupId: </td><td><b>org.example</b></td></tr>\n<tr><td>ArtifactId:</td><td><b>" + artifact
                + "</b> &nbsp; &nbsp; <i class=\"fas fa-download\"></i> " + downloads + "</td></tr>\n</table>";
    }

    /** A row of the portal's list as it was in December 2026; the plugin by its file, else by its name; the same after the cache. */
    @Test
    public void downloads() {
        List<PluginPortal.Plugin> rows = PluginPortal.parse("Found 3 plugins." + row(4, "Spring &amp; Boot", "nb-java", "234,819")
                + row(7, "Decompiler", "nb-java-decompiler", "79,360") + row(9, "Fast Search", "search", "12"));
        String catalog = "<module_updates><module distribution=\"https://plugins.example/download/8/nb-java-decompiler-1.2.nbm\" "
                + "downloadsize=\"1\" codenamebase=\"org.example.decompiler\" homepage=\"\"><manifest/></module></module_updates>";
        PluginPortal portal = PluginPortal.of(new PluginPortal(rows, PluginPortal.files(catalog)).lines());
        assertEquals(3, portal.plugins.size());
        assertEquals(234819, portal.find("x", "spring & boot").downloads);
        assertEquals(7, portal.find("org.example.decompiler", "Another Name").id);
        assertEquals(12, portal.find("y", "Fast Search").downloads);
        assertNull(portal.find("z", "Unknown"));
    }
}
