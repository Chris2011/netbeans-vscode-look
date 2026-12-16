package io.github.chris2011.netbeans.plugins.vscodelook.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import org.junit.Test;

public class StyledTextTest {

    private static StyledText cell() {
        StyledText t = new StyledText();
        t.setFont(new Font(Font.DIALOG, Font.PLAIN, 14));
        t.setForeground(Color.BLACK);
        return t;
    }

    @Test
    public void matchedCharactersAreParts() {
        assertEquals("OpenFile", cell().clear(null).addMatched("OpenFile", new int[] {0, 1, 4}, Color.RED).getText());
        assertEquals("OpenFile", cell().clear(null).addMatched("OpenFile", null, Color.RED).getText());
        assertEquals("a position behind the end does no harm", "ab", cell().clear(null).addMatched("ab", new int[] {5}, Color.RED).getText());
        int plain = cell().clear(null).add("OpenFile", null, false).getPreferredSize().width;
        int matched = cell().clear(null).addMatched("OpenFile", new int[] {0, 1, 2, 3, 4, 5, 6, 7}, Color.RED).getPreferredSize().width;
        assertTrue("matches are bold: " + plain + " / " + matched, matched > plain);
    }

    @Test
    public void textIsAsWideAsInALabel() {
        javax.swing.JLabel label = new javax.swing.JLabel("SideBar.java");
        StyledText t = cell().clear(null).add("SideBar.java", null, false);
        label.setFont(t.getFont());
        assertEquals(label.getPreferredSize().width, t.getPreferredSize().width);
        assertEquals(label.getClientProperty(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING),
                t.getClientProperty(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING));
    }

    /** Colors of the parts are painted; a text too wide for the cell stays inside it. */
    @Test
    public void paintsPartsInsideItsWidth() {
        StyledText t = cell();
        t.clear(null).add("12  ", Color.GREEN, false).mark("match", Color.YELLOW).add(" and a long rest of the line", Color.BLUE, false);
        t.setSize(120, t.getPreferredSize().height);
        BufferedImage img = new BufferedImage(200, t.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 200, 50);
        t.paint(g);
        boolean yellow = false;
        boolean blue = false;
        for (int x = 0; x < 200; x++) {
            for (int y = 0; y < img.getHeight(); y++) {
                Color c = new Color(img.getRGB(x, y));
                yellow |= c.equals(Color.YELLOW);
                blue |= c.getBlue() > 200 && c.getRed() < 120;
                assertTrue("outside at " + x, x < 120 || c.equals(Color.WHITE));
            }
        }
        assertTrue("mark", yellow);
        assertTrue("color", blue);
    }
}
