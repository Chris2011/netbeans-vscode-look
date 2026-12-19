package io.github.chris2011.netbeans.plugins.vscodelook.titlebar;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.viewmode.CompactMode;
import org.openide.awt.ToolbarPool;

/**
 * Large icons in NetBeans' main tool bar (24 px instead of 16), next to the larger UI font; small ones in the compact
 * mode or with the option off. NetBeans' own setting ({@link ToolbarPool#setPreferredIconSize}); the size before is
 * remembered and comes back on uninstall.
 */
public final class ToolbarIcons {

    /** Option: the icons are large. */
    public static final String LARGE_ICONS = "toolbarIcons.large";
    static final String BEFORE = "toolbarIconSize.before";
    static final int LARGE = 24;
    static final int SMALL = 16;

    private ToolbarIcons() {
    }

    /** The size of the options; also when they changed. */
    public static void install() {
        ToolbarPool pool = ToolbarPool.getDefault();
        int now = pool.getPreferredIconSize();
        int want = CompactMode.isOn() || !Settings.prefs().getBoolean(LARGE_ICONS, true) ? SMALL : LARGE;
        if (now != want) {
            if (Settings.prefs().getInt(BEFORE, -1) < 0) { // else it is our own other size
                Settings.prefs().putInt(BEFORE, now);
            }
            pool.setPreferredIconSize(want);
        }
    }

    public static void uninstall() {
        int before = Settings.prefs().getInt(BEFORE, -1);
        if (before > 0) {
            ToolbarPool.getDefault().setPreferredIconSize(before);
            Settings.prefs().remove(BEFORE);
        }
    }
}
