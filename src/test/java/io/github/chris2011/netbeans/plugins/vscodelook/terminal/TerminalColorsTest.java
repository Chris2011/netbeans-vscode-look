package io.github.chris2011.netbeans.plugins.vscodelook.terminal;

import static org.junit.Assert.assertEquals;

import com.jediterm.terminal.TextStyle;
import org.junit.Test;

/** Characters without own colors use the theme's terminal colors, not JediTerm's black on white (SPEC.md 2h). */
public class TerminalColorsTest {

    @Test
    public void defaultCharacterStyleIsThePanelColors() {
        TerminalSession.ThemeSettings settings = new TerminalSession.ThemeSettings();
        TextStyle style = settings.getDefaultStyle();
        java.awt.Color bg = TerminalSession.ThemeSettings.background();
        java.awt.Color fg = TerminalSession.ThemeSettings.foreground();
        assertEquals(bg.getRGB() & 0xFFFFFF, style.getBackground().toColor().getRGB() & 0xFFFFFF);
        assertEquals(fg.getRGB() & 0xFFFFFF, style.getForeground().toColor().getRGB() & 0xFFFFFF);
    }
}
