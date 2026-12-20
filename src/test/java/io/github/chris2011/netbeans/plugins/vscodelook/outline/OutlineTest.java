package io.github.chris2011.netbeans.plugins.vscodelook.outline;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** The editor outline: lines with their colors. */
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
    public void exactColorsStayWhileOneTypes() {
        OutlineText.Source before = source("int a;\nint b;", 1);
        OutlineText.Source now = source("int a;\nlong x;\nint b;", 2);
        OutlineText.keep(before, now);
        assertArrayEquals(new int[] {1, 1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 2, 2, 2, 1, 1, 1, 1, 1, 1}, now.colors);
        now = source("in;\nint b;", 2);
        OutlineText.keep(before, now);
        assertArrayEquals(new int[] {1, 1, 1, 1, 1, 1, 1, 1, 1, 1}, now.colors);
        now = source("", 2);
        OutlineText.keep(before, now);
        assertEquals(0, now.colors.length);
    }

    private static OutlineText.Source source(String text, int color) {
        OutlineText.Source s = new OutlineText.Source();
        s.all = text;
        s.colors = new int[text.length()];
        java.util.Arrays.fill(s.colors, color);
        return s;
    }

    /** One text in two colors, clipped as NetBeans' editors do it. */
    @Test
    public void colorsAnEditorPaintsWith() {
        java.util.List<TextColors.Run> runs = new java.util.ArrayList<>();
        java.awt.Graphics2D real = new java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_RGB).createGraphics();
        TextColors g = new TextColors(real, new java.awt.Rectangle(0, 0, 500, 100), runs);
        java.awt.font.TextLayout t = new java.awt.font.TextLayout("red blue", new java.awt.Font("Monospaced", java.awt.Font.PLAIN, 12), g.getFontRenderContext());
        double half = t.getAdvance() / 2;
        java.awt.Shape all = g.getClip();
        g.clip(new java.awt.geom.Rectangle2D.Double(10, 0, half, 20));
        g.setColor(java.awt.Color.RED);
        t.draw(g, 10, 15);
        g.setClip(all);
        g.clip(new java.awt.geom.Rectangle2D.Double(10 + half, 0, half, 20));
        g.setColor(java.awt.Color.BLUE);
        t.draw(g, 10, 15);
        assertEquals(2, runs.size());
        assertEquals(0xFFFF0000, runs.get(0).rgb);
        assertEquals(10, runs.get(0).from, 0.01);
        assertEquals(10 + half, runs.get(0).to, 0.01);
        assertEquals(0xFF0000FF, runs.get(1).rgb);
        assertEquals(10 + half, runs.get(1).from, 0.01);
        assertEquals(10 + 2 * half, runs.get(1).to, 0.01);
    }
}
