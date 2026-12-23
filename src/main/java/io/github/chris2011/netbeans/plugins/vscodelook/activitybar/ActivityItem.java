package io.github.chris2011.netbeans.plugins.vscodelook.activitybar;

import java.util.function.IntSupplier;
import org.openide.windows.TopComponent;
import static io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar.*;
/** One entry: a side bar view, a NetBeans window (TopComponent id) or an action from the layer. */
public final class ActivityItem {
    public final String name;
    public final String icon;
    public final String viewId;
    public final String windowId;
    final String actionPath;
    public final IntSupplier badge;
    /** The window lives in the side bar column (like VS Code's Run and Debug, Outline). */
    public final boolean sideBar;

    public ActivityItem(String name, String icon, String viewId, String windowId, String actionPath, IntSupplier badge) {
        this(name, icon, viewId, windowId, actionPath, badge, false);
    }

    public ActivityItem(String name, String icon, String viewId, String windowId, String actionPath, IntSupplier badge,
            boolean sideBar) {
        this.name = name;
        this.icon = icon;
        this.viewId = viewId;
        this.windowId = windowId;
        this.actionPath = actionPath;
        this.badge = badge;
        this.sideBar = sideBar;
    }

    /** Tells items apart; views made of a section have the icon of another one. */
    public String key() {
        return viewId != null ? viewId : windowId != null ? windowId : name;
    }
}
