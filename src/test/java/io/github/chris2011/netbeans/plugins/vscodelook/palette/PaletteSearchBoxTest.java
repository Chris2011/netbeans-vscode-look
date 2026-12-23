package io.github.chris2011.netbeans.plugins.vscodelook.palette;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PaletteSearchBoxTest {

    /** Only the drawn box is clickable; the free title bar width around it is not. */
    @Test
    public void onlyTheBoxTakesTheMouse() {
        PaletteSearchBox box = new PaletteSearchBox();
        box.setSize(1200, 30);
        java.awt.Rectangle r = box.box();
        assertTrue(box.contains(r.x + r.width / 2, r.y + r.height / 2));
        assertFalse(box.contains(5, 15));
        assertFalse(box.contains(1195, 15));
        assertFalse(box.contains(r.x - 2, r.y + r.height / 2));
    }

    /** What FlatLaf asks: beside the box the window is moved and maximized, on it not. */
    @Test
    @SuppressWarnings("unchecked")
    public void theFreeWidthIsTitleBar() {
        PaletteSearchBox box = new PaletteSearchBox();
        box.setSize(1200, 30);
        box.setFont(new java.awt.Font("Dialog", java.awt.Font.PLAIN, 12));
        box.paint(new java.awt.image.BufferedImage(1200, 30, java.awt.image.BufferedImage.TYPE_INT_ARGB).createGraphics());
        java.util.function.Function<java.awt.Point, Boolean> caption =
                (java.util.function.Function<java.awt.Point, Boolean>) box.getClientProperty(com.formdev.flatlaf.FlatClientProperties.COMPONENT_TITLE_BAR_CAPTION);
        assertTrue(caption.apply(new java.awt.Point(5, 15)));
        assertTrue(caption.apply(new java.awt.Point(1195, 15)));
        assertFalse(caption.apply(new java.awt.Point(600, 15)));
    }
}
