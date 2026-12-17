package io.github.chris2011.netbeans.plugins.vscodelook.debug;

import io.github.chris2011.netbeans.plugins.vscodelook.contrib.Contributions;
import java.util.List;
import javax.swing.JComponent;
import org.netbeans.spi.debugger.ui.ViewFactory;

/**
 * VS Code's "Run and Debug" side bar view: Variables, Watch, Call Stack, Breakpoints, Threads and Sessions as movable
 * sections. Each window gets components of its own from the debugger's public {@link ViewFactory} (the same models as
 * NetBeans' windows of these names); a project window shows it instead of NetBeans' Debugging window, which exists
 * once, in the main window.
 */
public final class DebugView {

    public static final String ID = "debug";
    public static final String TITLE = "Run and Debug";
    private static final String RES = "org/netbeans/modules/debugger/resources/";

    private DebugView() {
    }

    /** The sections, in VS Code's order. */
    public static List<Contributions.Section> sections() {
        return List.of(
                section("Variables", "LocalsView", "localsView/local_variable_16.png", true),
                section("Watch", "WatchesView", "watchesView/watch_16.png", true),
                section("Call Stack", "CallStackView", "callStackView/call_stack_16.png", true),
                section("Breakpoints", "BreakpointsView", "breakpointsView/Breakpoints.png", true),
                section("Threads", "ThreadsView", "threadsView/thread_running_16.png", false),
                section("Sessions", "SessionsView", "sessionsView/session_16.png", false));
    }

    private static Contributions.Section section(String title, String view, String icon, boolean expanded) {
        return new Contributions.Section(ID + "." + view, title, expanded, () -> component(view, icon));
    }

    /** A new view of the debugger's models for {@code view}; it follows the current session while it is shown. */
    static JComponent component(String view, String icon) {
        return ViewFactory.getDefault().createViewComponent(RES + icon, view, null, null);
    }
}
