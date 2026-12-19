package io.github.chris2011.netbeans.plugins.vscodelook.outline;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The editor outline: lines with their colors, and the lens under the mouse. */
public class OutlineTest {

    @Test
    public void linesWithColorsAndTabs() {
        OutlineText t = OutlineText.split("a\tb\n\nxyz", new int[] {1, 2, 3, 0, 0, 4, 5, 6}, 4);
        assertArrayEquals(new String[] {"a   b", "", "xyz"}, t.lines);
        assertArrayEquals(new int[] {1, 2, 2, 2, 3}, t.colors[0]);
        assertArrayEquals(new int[] {4, 5, 6}, t.colors[2]);
        assertNull("one color", OutlineText.split("a", null, 4).colors[0]);
        assertEquals(OutlineText.COLUMNS, OutlineText.split("x".repeat(500), null, 4).lines[0].length());
        assertEquals("an empty document has a line", 1, OutlineText.split("", null, 4).lines.length);
    }

    @Test
    public void lensKeepsTheLineUnderTheMouseAndShrinksAround() {
        Fisheye eye = new Fisheye(50, 100, 200, 0.5, 2, 17, 600);
        assertEquals(50 - Fisheye.REACH, eye.first);
        assertEquals(50 + Fisheye.REACH, eye.last());
        double top = eye.tops[50 - eye.first];
        double bottom = eye.tops[51 - eye.first];
        assertEquals("the largest", 17, bottom - top, 0.001);
        assertEquals("the mouse is in its middle", 200, (top + bottom) / 2, 0.001);
        double before = 17;
        for (int i = 51; i <= eye.last(); i++) {
            double h = eye.tops[i + 1 - eye.first] - eye.tops[i - eye.first];
            assertTrue(h < before && h >= 2);
            before = h;
        }
        Fisheye start = new Fisheye(0, 3, 1, 0.5, 2, 17, 600);
        assertEquals("not before the first line", 0, start.first);
        assertEquals("not after the last", 2, start.last());
        assertEquals(4, start.tops.length);
        assertEquals("all lines are seen at the upper edge", Fisheye.MARGIN, start.tops[0], 0.001);
        Fisheye end = new Fisheye(99, 100, 599, 0.5, 2, 17, 600);
        assertEquals("and at the lower edge", 600 - Fisheye.MARGIN, end.tops[end.tops.length - 1], 0.001);
    }
}
