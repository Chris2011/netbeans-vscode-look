package io.github.chris2011.netbeans.plugins.vscodelook.theme;

import static org.junit.Assert.assertTrue;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import org.junit.Test;

/** Text on colored parts stays readable in both modes (a pressed tool bar toggle once was dark text on blue). */
public class LightContrastTest {

    private static final String[][] PAIRS = {
        {"Button.background", "Button.foreground"}, {"Button.hoverBackground", "Button.foreground"},
        {"Button.default.background", "Button.default.foreground"}, {"Button.default.hoverBackground", "Button.default.foreground"},
        {"Button.default.focusedBackground", "Button.default.foreground"},
        {"ToggleButton.selectedBackground", "ToggleButton.selectedForeground"},
        {"ToggleButton.toolbar.selectedBackground", "ToggleButton.toolbar.selectedForeground"},
        {"MenuItem.selectionBackground", "MenuItem.selectionForeground"}, {"MenuItem.background", "MenuItem.acceleratorForeground"},
        {"Tree.selectionBackground", "Tree.selectionForeground"}, {"Tree.selectionInactiveBackground", "Tree.selectionInactiveForeground"},
        {"EditorTab.background", "EditorTab.foreground"}, {"ActivityBar.badgeBackground", "ActivityBar.badgeForeground"},
        {"@background", "VSCodeLook.descriptionForeground"}, {"@background", "nb.versioning.textannotation.color"},
        {"nb.diff.added.color", "@foreground"}, {"nb.diff.changed.color", "@foreground"}, {"nb.diff.deleted.color", "@foreground"},
        {"nb.diff.applied.color", "@foreground"}, {"nb.diff.notapplied.color", "@foreground"}, {"nb.diff.unresolved.color", "@foreground"}};

    @Test
    public void textIsReadable() throws Exception {
        Properties p = new Properties();
        p.load(new InputStreamReader(ThemeInstaller.class.getResourceAsStream("LookAndFeel/FlatLaf.properties"), StandardCharsets.UTF_8));
        for (String mode : new String[] {"[dark]", "[light]"}) {
            for (String[] pair : PAIRS) {
                double c = contrast(color(p, mode, pair[0]), color(p, mode, pair[1]));
                assertTrue(mode + pair[0] + " / " + pair[1] + ": " + c, c >= 4.3); // white on VS Code's dark blue is 4.5
            }
        }
    }

    private static double[] color(Properties p, String mode, String key) {
        String v = p.getProperty(mode + key);
        if (v.startsWith("@")) {
            return color(p, mode, v);
        }
        double[] c = rgb(v);
        if (v.length() == 9) { // translucent: on the background
            double a = Integer.parseInt(v.substring(7), 16) / 255.0;
            double[] b = color(p, mode, "@background");
            for (int i = 0; i < 3; i++) {
                c[i] = c[i] * a + b[i] * (1 - a);
            }
        }
        return c;
    }

    private static double[] rgb(String v) {
        return new double[] {Integer.parseInt(v.substring(1, 3), 16), Integer.parseInt(v.substring(3, 5), 16),
            Integer.parseInt(v.substring(5, 7), 16)};
    }

    /** WCAG contrast ratio. */
    private static double contrast(double[] a, double[] b) {
        double x = luminance(a);
        double y = luminance(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    private static double luminance(double[] c) {
        double[] w = {0.2126, 0.7152, 0.0722};
        double l = 0;
        for (int i = 0; i < 3; i++) {
            double v = c[i] / 255;
            l += w[i] * (v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4));
        }
        return l;
    }
}
