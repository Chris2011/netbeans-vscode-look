package io.github.chris2011.netbeans.plugins.vscodelook.activitybar;

/**
 * A window besides the main window with an activity bar of its own (a project window, SPEC.md 3): its icons show
 * and toggle what this window shows, not the main window's side bar.
 */
public interface ActivityHost {

    /** The item is in this window's bar (NetBeans' windows that exist once may not be). */
    default boolean offers(ActivityItem item) {
        return true;
    }

    /** The item's view or window is shown in this window. */
    boolean isActive(ActivityItem item);

    /** Click on the item in this window's bar. */
    void activate(ActivityItem item, Object source);

    /** The number on the item's icon for this window's projects. */
    int badge(ActivityItem item);

    /** The side bar of this window shows the view. */
    boolean isShowing(String view);

    /** Shows a side bar view in this window (no toggling). */
    void show(String view);

    /** Shows Search in this window with {@code text} searched. */
    void searchFor(String text);

    /** Shows Search in this window, limited to {@code include}. */
    void searchIn(String include);

    /** The terminals of this window. */
    io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalPanel terminal();

    /** Nodes selected in a tree of this window's side bar: the context of menus and shortcuts. */
    void select(org.openide.nodes.Node[] nodes);
}
