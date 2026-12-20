package io.github.chris2011.netbeans.plugins.vscodelook.theme;

import static org.junit.Assert.assertEquals;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.function.Predicate;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.LookAndFeel;
import javax.swing.UIManager;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Blue buttons stay blue under the mouse, pressed and focused: their text is white (it was on nearly white in the light theme). */
public class AccentButtonTest {

    private static final String THEME = ThemeInstaller.class.getPackageName() + ".LookAndFeel";
    private final LookAndFeel before = UIManager.getLookAndFeel();

    @Before
    public void setUp() {
        FlatLaf.registerCustomDefaultsSource(THEME, ThemeInstaller.class.getClassLoader());
    }

    @After
    public void tearDown() throws Exception {
        FlatLaf.unregisterCustomDefaultsSource(THEME, ThemeInstaller.class.getClassLoader());
        UIManager.setLookAndFeel(before);
    }

    @Test
    public void light() throws Exception {
        UIManager.setLookAndFeel(new FlatLightLaf());
        assertEquals("normal 0069CC, hover 0063C1, pressed 0058AD, focused 0069CC", colors());
    }

    @Test
    public void dark() throws Exception {
        UIManager.setLookAndFeel(new FlatDarkLaf());
        assertEquals("normal 0078D4, hover 026EC1, pressed 005BA4, focused 0078D4", colors());
    }

    private static String colors() {
        JButton b = new JButton("x");
        b.putClientProperty("FlatLaf.style", Colors.ACCENT_BUTTON);
        b.setSize(200, 28);
        String normal = color(b);
        b.getModel().setRollover(true);
        String hover = color(b);
        b.getModel().setArmed(true);
        b.getModel().setPressed(true);
        String pressed = color(b);
        b.getModel().setArmed(false);
        b.getModel().setPressed(false);
        b.getModel().setRollover(false);
        b.putClientProperty("JComponent.focusOwner", (Predicate<JComponent>) c -> true);
        return "normal " + normal + ", hover " + hover + ", pressed " + pressed + ", focused " + color(b);
    }

    private static String color(JButton b) {
        BufferedImage i = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = i.createGraphics();
        b.paint(g);
        g.dispose();
        return String.format("%06X", i.getRGB(20, 14) & 0xFFFFFF);
    }
}
