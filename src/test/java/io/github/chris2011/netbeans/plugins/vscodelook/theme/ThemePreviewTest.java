package io.github.chris2011.netbeans.plugins.vscodelook.theme;

import static org.junit.Assert.assertEquals;

import com.formdev.flatlaf.FlatLightLaf;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIDefaults;
import javax.swing.UIManager;
import org.junit.Test;

/** The picture has the colors of the other theme, and the theme in use is as before. */
public class ThemePreviewTest {

    @Test
    public void anotherThemeWithoutUsingIt() throws Exception {
        LookAndFeel before = UIManager.getLookAndFeel();
        SwingUtilities.invokeAndWait(() -> {
            try {
                UIManager.setLookAndFeel(new FlatLightLaf());
                Color light = UIManager.getColor("Panel.background");
                for (String id : new String[] {"Dracula", "arc_theme_dark", "FlatLaf macOS Light"}) {
                    UIDefaults values = ColorThemes.create(id, true).getDefaults();
                    BufferedImage image = ThemePreview.paint(values, 520, 250, 1);
                    ImageIO.write(image, "png", new File("build", "theme-preview-" + id.replace(' ', '-') + ".png"));
                    assertEquals(id + ": the activity bar", values.getColor("ActivityBar.background").getRGB(), image.getRGB(3, 240));
                    assertEquals(id + ": the panel", values.getColor("Panel.background").getRGB(), image.getRGB(515, 245));
                    assertEquals("the one in use stays", light, UIManager.getColor("Panel.background"));
                }
                UIManager.setLookAndFeel(before);
            } catch (Exception ex) {
                throw new AssertionError(ex);
            }
        });
    }
}
