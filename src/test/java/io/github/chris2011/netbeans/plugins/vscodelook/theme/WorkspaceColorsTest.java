package io.github.chris2011.netbeans.plugins.vscodelook.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.util.Map;
import org.junit.Test;

/** Colors of the windows by project. */
public class WorkspaceColorsTest {

    @Test
    public void everyColorIsReadableInBothThemes() {
        for (int rgb = 0; rgb <= 0xFFFFFF; rgb += 0x0F0F0F / 5) {
            readable(new Color(rgb));
        }
        WorkspaceColors.THEMES.values().forEach(c -> readable(Color.decode(c)));
    }

    private static void readable(Color c) {
        assertTrue("dark " + c, WorkspaceColors.contrast(WorkspaceColors.fit(c, true), new Color(0xCCCCCC)) >= 4.5);
        assertTrue("dark bar " + c, WorkspaceColors.contrast(WorkspaceColors.bar(c, true), new Color(0xD7D7D7)) >= 4.5);
        assertTrue("light " + c, WorkspaceColors.contrast(WorkspaceColors.fit(c, false), new Color(0x202020)) >= 7);
        assertTrue("light bar " + c, WorkspaceColors.contrast(WorkspaceColors.bar(c, false), new Color(0x202020)) >= 7);
    }

    @Test
    public void marksAreSeen() {
        for (Color back : new Color[] {new Color(0x181818), new Color(0xFAFAFD)}) {
            WorkspaceColors.THEMES.values().forEach(c -> assertTrue(c, WorkspaceColors.contrast(WorkspaceColors.mark(Color.decode(c), back), back) >= 3));
        }
    }

    @Test
    public void chosen() {
        assertEquals(Map.of("C:\\a b", "#A34A12", "/x", "none"), WorkspaceColors.parse("C:\\a b|#A34A12|/x|none|/y|red|"));
        assertEquals("always the same", WorkspaceColors.automatic("shop"), WorkspaceColors.automatic("shop"));
        assertTrue(WorkspaceColors.THEMES.containsValue(WorkspaceColors.automatic("a project")));
        assertTrue("names get different ones", java.util.stream.IntStream.range(0, 50).mapToObj(i -> WorkspaceColors.automatic("project" + i))
                .distinct().count() > 4);
    }
}
