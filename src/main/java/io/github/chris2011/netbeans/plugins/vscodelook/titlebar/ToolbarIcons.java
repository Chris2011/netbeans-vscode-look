package io.github.chris2011.netbeans.plugins.vscodelook.titlebar;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import org.openide.awt.ToolbarPool;

/**
 * Large icons in NetBeans' main tool bar (24 px instead of 16), next to the larger UI font. NetBeans' own setting
 * ({@link ToolbarPool#setPreferredIconSize}); the size before is remembered and comes back on uninstall.
 */
public final class ToolbarIcons {

    static final String BEFORE = "toolbarIconSize.before";
    static final int LARGE = 24;

    private ToolbarIcons() {
    }

    public static void install() {
        ToolbarPool pool = ToolbarPool.getDefault();
        int now = pool.getPreferredIconSize();
        if (now != LARGE) {
            Settings.prefs().putInt(BEFORE, now);
            pool.setPreferredIconSize(LARGE);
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
