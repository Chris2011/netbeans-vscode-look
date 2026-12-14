package io.github.chris2011.netbeans.plugins.vscodelook.palette;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.awt.Label;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import org.junit.After;
import org.junit.Test;

/** The key rules of the palette: VS Code keys and IntelliJ's double Shift. */
public class PaletteKeysTest {

    private static final Label SOURCE = new Label();

    private static KeyEvent key(int id, long when, int mods, int code) {
        return new KeyEvent(SOURCE, id, when, mods, code, KeyEvent.CHAR_UNDEFINED);
    }

    @After
    public void tearDown() throws Exception {
        Settings.prefs().clear();
    }

    @Test
    public void vsCodeKeys() {
        PaletteKeys k = new PaletteKeys();
        assertEquals(Palette.Mode.FILES, k.modeFor(key(KeyEvent.KEY_PRESSED, 0, InputEvent.CTRL_DOWN_MASK, KeyEvent.VK_P)));
        assertEquals(Palette.Mode.COMMANDS, k.modeFor(key(KeyEvent.KEY_PRESSED, 0,
                InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK, KeyEvent.VK_P)));
        assertEquals(Palette.Mode.EVERYWHERE, k.modeFor(key(KeyEvent.KEY_PRESSED, 0, InputEvent.CTRL_DOWN_MASK, KeyEvent.VK_I)));
        assertNull(k.modeFor(key(KeyEvent.KEY_PRESSED, 0, InputEvent.CTRL_DOWN_MASK | InputEvent.ALT_DOWN_MASK, KeyEvent.VK_P)));
        Settings.prefs().putBoolean(Settings.KEYS_VSCODE, false);
        assertNull("switched off", k.modeFor(key(KeyEvent.KEY_PRESSED, 0, InputEvent.CTRL_DOWN_MASK, KeyEvent.VK_P)));
    }

    @Test
    public void doubleShift() {
        PaletteKeys k = new PaletteKeys();
        assertNull(k.modeFor(key(KeyEvent.KEY_PRESSED, 1000, InputEvent.SHIFT_DOWN_MASK, KeyEvent.VK_SHIFT)));
        assertNull(k.modeFor(key(KeyEvent.KEY_RELEASED, 1080, 0, KeyEvent.VK_SHIFT)));
        assertEquals(Palette.Mode.EVERYWHERE, k.modeFor(key(KeyEvent.KEY_PRESSED, 1250, InputEvent.SHIFT_DOWN_MASK, KeyEvent.VK_SHIFT)));
    }

    @Test
    public void slowOrInterruptedShiftIsNoDoubleShift() {
        PaletteKeys k = new PaletteKeys();
        k.modeFor(key(KeyEvent.KEY_PRESSED, 1000, InputEvent.SHIFT_DOWN_MASK, KeyEvent.VK_SHIFT));
        k.modeFor(key(KeyEvent.KEY_RELEASED, 1050, 0, KeyEvent.VK_SHIFT));
        assertNull("too slow", k.modeFor(key(KeyEvent.KEY_PRESSED, 1600, InputEvent.SHIFT_DOWN_MASK, KeyEvent.VK_SHIFT)));

        k.modeFor(key(KeyEvent.KEY_RELEASED, 1650, 0, KeyEvent.VK_SHIFT));
        k.modeFor(key(KeyEvent.KEY_PRESSED, 1700, 0, KeyEvent.VK_A)); // typing in between
        assertNull(k.modeFor(key(KeyEvent.KEY_PRESSED, 1750, InputEvent.SHIFT_DOWN_MASK, KeyEvent.VK_SHIFT)));

        k.modeFor(key(KeyEvent.KEY_RELEASED, 1800, 0, KeyEvent.VK_SHIFT));
        Settings.prefs().putBoolean(Settings.KEYS_SHIFT_SHIFT, false);
        assertNull("switched off", k.modeFor(key(KeyEvent.KEY_PRESSED, 1900, InputEvent.SHIFT_DOWN_MASK, KeyEvent.VK_SHIFT)));
    }
}
