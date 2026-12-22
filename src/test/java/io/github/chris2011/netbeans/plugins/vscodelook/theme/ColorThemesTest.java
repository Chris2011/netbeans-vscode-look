package io.github.chris2011.netbeans.plugins.vscodelook.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.formdev.flatlaf.FlatLaf;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.UIDefaults;
import org.junit.Test;

/** Every theme to choose from loads, with our own keys made of its colors, and none in the colors of VS Code. */
public class ColorThemesTest {

    @Test
    public void everyThemeHasOurKeys() {
        Map<String, String> all = ColorThemes.choices();
        assertTrue(all.size() > 50);
        assertEquals("names are different", all.size(), all.values().stream().distinct().count());
        List<String> bad = new ArrayList<>();
        for (String id : all.keySet()) {
            FlatLaf laf = ColorThemes.create(id, true);
            assertNotNull(id, laf);
            if (id.isEmpty()) {
                continue; // its colors are in the config folder
            }
            UIDefaults d = laf.getDefaults();
            Color back = d.getColor("ActivityBar.background");
            if (!d.getColor("Panel.background").equals(back)) {
                bad.add(id + ": activity bar " + back);
            }
            for (String key : new String[] {"ActivityBar.foreground", "ActivityBar.inactiveForeground", "VSCodeLook.descriptionForeground"}) {
                double c = contrast(d.getColor(key), back);
                if (c < 2.5) { // some themes are pale by themselves
                    bad.add(id + ": " + key + " " + c);
                }
            }
            for (String key : new String[] {"ActivityBar.activeBorder", "ActivityBar.border", "VSCodeLook.pane.border", "VSCodeLook.commandCenter.border"}) {
                if (d.getColor(key) == null) { // FlatLaf takes keys that end like this for borders
                    bad.add(id + ": " + key + " is no color");
                }
            }
            if (d.getColor("VSCodeLook.git.added") == null || d.getInt("Tree.rowHeight") == 0 || d.getInt("VSCodeLook.pane.arc") != 12) {
                bad.add(id + ": sizes and meanings");
            }
        }
        assertEquals(List.of(), bad);
        assertNull("a theme that is gone", ColorThemes.create("gone", true));
    }

    private static double contrast(Color a, Color b) {
        double x = luminance(a);
        double y = luminance(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    private static double luminance(Color c) {
        double l = 0;
        double[] w = {0.2126, 0.7152, 0.0722};
        int[] rgb = {c.getRed(), c.getGreen(), c.getBlue()};
        for (int i = 0; i < 3; i++) {
            double v = rgb[i] / 255.0;
            l += w[i] * (v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4));
        }
        return l;
    }
}
