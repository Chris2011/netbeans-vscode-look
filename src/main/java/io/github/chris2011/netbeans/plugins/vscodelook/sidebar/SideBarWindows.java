package io.github.chris2011.netbeans.plugins.vscodelook.sidebar;

import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityItem;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Windows;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;

import java.util.prefs.BackingStoreException;
import org.openide.windows.Mode;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/**
 * NetBeans windows that VS Code shows in its side bar (Debugging, Navigator) are docked into the side bar column,
 * so no second column opens at the left (SPEC.md 2.1). In single-view mode the column shows one of them or the
 * SideBar views at a time. Their original modes are remembered and restored on uninstall.
 */
public final class SideBarWindows {

    public static final String MODE = "vscodeSideBar";
    private static final String ORIGINAL = "originalMode.";

    private SideBarWindows() {
    }

    /** Docks {@code tc} into the side bar column and shows it; in single-view mode the rest of the column closes. */
    public static void show(TopComponent tc, String id) {
        WindowManager wm = WindowManager.getDefault();
        Mode column = wm.findMode(MODE);
        Mode current = wm.findMode(tc);
        if (column != null && current != column) {
            if (current != null && Settings.prefs().get(ORIGINAL + id, null) == null) {
                Settings.prefs().put(ORIGINAL + id, current.getName());
            }
            column.dockInto(tc);
        }
        if (!Settings.multipleViews()) {
            closeOthers(tc);
        }
        tc.open();
        tc.requestActive();
    }

    /** Modes of NetBeans' left column; windows opened there move into the side bar column. */
    static final java.util.List<String> LEFT_MODES = java.util.List.of("explorer", "navigator");

    /** True when {@code tc} sits in one of NetBeans' left column modes. */
    public static boolean inLeftColumn(TopComponent tc) {
        Mode mode = WindowManager.getDefault().findMode(tc);
        return mode != null && LEFT_MODES.contains(mode.getName());
    }

    /** Moves a window of the left column into the side bar column (as a tab), remembering where it came from. */
    static void adopt(TopComponent tc) {
        WindowManager wm = WindowManager.getDefault();
        Mode column = wm.findMode(MODE);
        Mode current = wm.findMode(tc);
        String id = wm.findTopComponentID(tc);
        if (column == null || current == null || current == column || id == null) {
            return;
        }
        if (Settings.prefs().get(ORIGINAL + id, null) == null) {
            Settings.prefs().put(ORIGINAL + id, current.getName());
        }
        column.dockInto(tc);
    }

    /** Closes everything in the side bar column except {@code keep}: the SideBar views and the side bar windows. */
    static void closeOthers(TopComponent keep) {
        for (ActivityItem item : ActivityBar.items()) {
            TopComponent tc = item.sideBar ? Windows.opened(item.windowId) : null;
            if (tc != null && tc != keep) {
                tc.close();
            }
        }
        TopComponent sideBar = Windows.opened(SideBar.ID);
        if (sideBar != null && sideBar != keep) {
            sideBar.close();
        }
    }

    /** Puts the docked windows back into the modes they came from. */
    public static void restoreModes() {
        try {
            for (String key : Settings.prefs().keys()) {
                if (!key.startsWith(ORIGINAL)) {
                    continue;
                }
                TopComponent tc = Windows.finder.apply(key.substring(ORIGINAL.length()));
                Mode mode = WindowManager.getDefault().findMode(Settings.prefs().get(key, ""));
                if (tc != null && mode != null) {
                    mode.dockInto(tc);
                }
                Settings.prefs().remove(key);
            }
        } catch (BackingStoreException ex) {
            // preferences unreadable: the windows stay where they are
        }
    }
}
