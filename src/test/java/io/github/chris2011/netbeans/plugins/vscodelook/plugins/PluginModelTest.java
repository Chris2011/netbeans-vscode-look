package io.github.chris2011.netbeans.plugins.vscodelook.plugins;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.stream.Collectors;
import org.junit.Test;

public class PluginModelTest {

    private static PluginModel.Entry entry(String code, String name, String installed, String available, boolean enabled) {
        return new PluginModel.Entry(code, name, "Does " + name.toLowerCase(), "Editing", installed, available, enabled, null);
    }

    private static final List<PluginModel.Entry> ALL = List.of(
            entry("a.git", "Git Log", "1.2", "1.10", true),       // update: 1.10 > 1.2 (not string order)
            entry("b.mark", "Markdown", "2.0", "2.0", true),      // installed, current
            entry("c.off", "Old Stuff", "1.0", null, false),      // installed, disabled
            entry("d.new", "Rainbow Braces", null, "0.9", false), // available
            entry("e.none", "Ghost", null, null, false));         // neither: not shown

    private static List<String> names(List<PluginModel.Entry> l) {
        return l.stream().map(e -> e.name).collect(Collectors.toList());
    }

    @Test
    public void groupsInstalledUpdatesAndAvailable() {
        PluginModel.Groups g = PluginModel.group(ALL, "");
        assertEquals(List.of("Git Log", "Markdown", "Old Stuff"), names(g.installed));
        assertEquals(List.of("Git Log"), names(g.updates));
        assertEquals(List.of("Rainbow Braces"), names(g.available));
    }

    @Test
    public void searchMatchesNameCodeNameAndDescription() {
        assertEquals(List.of("Markdown"), names(PluginModel.group(ALL, "mark").installed));
        assertEquals(List.of("Rainbow Braces"), names(PluginModel.group(ALL, "D.NEW").available));
        assertEquals(List.of("Git Log"), names(PluginModel.group(ALL, "does git").installed));
        assertTrue(PluginModel.group(ALL, "nothing like this").installed.isEmpty());
    }

    /** Swing's HTML view must not make objects or load images a catalog names. */
    @Test
    public void descriptions() {
        assertEquals("a<br>b", PluginModel.safeHtml("a\nb"));
        assertEquals("<p>x <b>y</b> &lt; 3</p>", PluginModel.safeHtml("<P style=\"background: url(http://x)\">x <b>y</b> < 3</P><!-- <b> -->"));
        assertEquals("<a href=\"https://x.org/?a=1\">l</a><a>m</a>", PluginModel.safeHtml("<a title='t' href='https://x.org/?a=1'>l</a><a href=\"file:///c\">m</a>"));
        assertEquals("t", PluginModel.safeHtml("<object classid=\"javax.swing.JButton\"><img src='http://x'>t</object><script>a<b</script>"));
        assertEquals("&lt;object classid=x", PluginModel.safeHtml("<object classid=x"));
    }

    @Test
    public void sorted() {
        PluginModel.Entry a = new PluginModel.Entry("a", "A", "", "", "1.0", null, false, null);
        PluginModel.Entry b = new PluginModel.Entry("b", "B", "", "", "1.0", null, true, null);
        PluginModel.Entry c = new PluginModel.Entry("c", "C", "", "", "1.0", null, true, null);
        b.downloads = 5;
        c.downloads = 257196;
        a.added = 3;
        b.added = 9;
        String[][] expected = {{"name", "ABC"}, {"downloads", "CBA"}, {"added", "BAC"}, {"enabled", "BCA"}, {"disabled", "ABC"}};
        for (String[] e : expected) {
            StringBuilder order = new StringBuilder();
            PluginModel.group(java.util.List.of(c, a, b), "", e[0]).installed.forEach(p -> order.append(p.name));
            assertEquals(e[0], e[1], order.toString());
        }
        assertEquals("999 257K 1.2M", PluginModel.shortCount(999) + " " + PluginModel.shortCount(257196) + " " + PluginModel.shortCount(1_250_000));
    }

    @Test
    public void primaryActionAndVersions() {
        assertEquals("Update", ALL.get(0).primaryAction());
        assertEquals("", ALL.get(1).primaryAction());
        assertEquals("", ALL.get(2).primaryAction());
        assertEquals("Install", ALL.get(3).primaryAction());
        assertEquals("Disable", ALL.get(0).switchAction());
        assertEquals("Enable", ALL.get(2).switchAction());
        assertEquals("Delete", ALL.get(2).deleteAction());
        assertEquals("", ALL.get(3).switchAction() + ALL.get(3).deleteAction());
        assertTrue(PluginModel.newer("1.10", "1.9"));
        assertFalse(PluginModel.newer("1.0", "1.0"));
        assertFalse("broken versions are no update", PluginModel.newer("x", "1.0"));
    }
}
