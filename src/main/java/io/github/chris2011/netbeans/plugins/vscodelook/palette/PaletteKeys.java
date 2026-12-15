package io.github.chris2011.netbeans.plugins.vscodelook.palette;

import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalPanel;

import java.awt.Component;
import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import javax.swing.SwingUtilities;
import org.openide.windows.WindowManager;

/**
 * Palette keys in the main window and the project windows (SPEC.md 2b): Ctrl+P files, Ctrl+Shift+P commands, Ctrl+I everywhere (VS Code keys,
 * switchable) and Shift twice everywhere (IntelliJ, switchable). A KeyEventDispatcher sees them before the editor,
 * whose own Ctrl+P (parameter hints) would otherwise win. Dialogs and other windows are left alone.
 */
public final class PaletteKeys implements KeyEventDispatcher {

    static final long DOUBLE_SHIFT_MS = 400;
    private static final int MODS = InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK
            | InputEvent.ALT_DOWN_MASK | InputEvent.META_DOWN_MASK;
    private static PaletteKeys installed;

    private long lastShiftRelease;
    private boolean shiftClean;

    public static void install() {
        if (installed == null) {
            installed = new PaletteKeys();
            KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(installed);
        }
    }

    public static boolean isInstalled() {
        return installed != null;
    }

    public static void uninstall() {
        if (installed != null) {
            KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(installed);
            installed = null;
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        Component c = e.getComponent();
        Window w = c == null ? null : (c instanceof Window ? (Window) c : SwingUtilities.getWindowAncestor(c));
        if (w == null || w != WindowManager.getDefault().getMainWindow() && !ProjectWindows.isProjectWindow(w)) {
            return false;
        }
        if (isTerminalToggle(e)) { // Ctrl+` (VS Code), also Ctrl+Ö / Ctrl+^ on German keyboards
            e.consume();
            SwingUtilities.invokeLater(TerminalPanel::toggle);
            return true;
        }
        Palette.Mode mode = modeFor(e);
        if (mode == null) {
            return false;
        }
        e.consume();
        SwingUtilities.invokeLater(() -> Palette.open(mode));
        return true;
    }

    static boolean isTerminalToggle(KeyEvent e) {
        if (e.getID() != KeyEvent.KEY_PRESSED || !Settings.keysVsCode()
                || (e.getModifiersEx() & MODS) != InputEvent.CTRL_DOWN_MASK) {
            return false;
        }
        int code = e.getKeyCode();
        return code == KeyEvent.VK_BACK_QUOTE || code == KeyEvent.VK_DEAD_CIRCUMFLEX || code == KeyEvent.VK_DEAD_GRAVE
                || e.getExtendedKeyCode() == KeyEvent.getExtendedKeyCodeForChar('\u00F6');
    }

    /** The palette mode this key event asks for, or null. Tracks Shift presses for the double Shift. */
    Palette.Mode modeFor(KeyEvent e) {
        int code = e.getKeyCode();
        if (code == KeyEvent.VK_SHIFT) {
            if (e.getID() == KeyEvent.KEY_PRESSED) {
                if (shiftClean && e.getWhen() - lastShiftRelease <= DOUBLE_SHIFT_MS && Settings.keysShiftShift()) {
                    shiftClean = false;
                    lastShiftRelease = 0;
                    return Palette.Mode.EVERYWHERE;
                }
                shiftClean = (e.getModifiersEx() & (MODS & ~InputEvent.SHIFT_DOWN_MASK)) == 0;
            } else if (e.getID() == KeyEvent.KEY_RELEASED) {
                lastShiftRelease = shiftClean ? e.getWhen() : 0;
            }
            return null;
        }
        if (e.getID() != KeyEvent.KEY_PRESSED) {
            return null;
        }
        shiftClean = false; // any other key between the two Shifts breaks the double Shift
        lastShiftRelease = 0;
        if (!Settings.keysVsCode()) {
            return null;
        }
        int mods = e.getModifiersEx() & MODS;
        if (code == KeyEvent.VK_P && mods == InputEvent.CTRL_DOWN_MASK) {
            return Palette.Mode.FILES;
        }
        if (code == KeyEvent.VK_P && mods == (InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK)) {
            return Palette.Mode.COMMANDS;
        }
        if (code == KeyEvent.VK_I && mods == InputEvent.CTRL_DOWN_MASK) {
            return Palette.Mode.EVERYWHERE;
        }
        return null;
    }
}
