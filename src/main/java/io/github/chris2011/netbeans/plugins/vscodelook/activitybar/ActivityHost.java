package io.github.chris2011.netbeans.plugins.vscodelook.activitybar;

/**
 * A window besides the main window with an activity bar of its own (a project window, SPEC.md 3): its icons show
 * and toggle what this window shows, not the main window's side bar.
 */
public interface ActivityHost {

    /** The item's view or window is shown in this window. */
    boolean isActive(ActivityItem item);

    /** Click on the item in this window's bar. */
    void activate(ActivityItem item, Object source);
}
