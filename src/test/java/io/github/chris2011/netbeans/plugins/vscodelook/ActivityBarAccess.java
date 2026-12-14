package io.github.chris2011.netbeans.plugins.vscodelook;

import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityTab;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityItem;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Windows;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.SectionLayout;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.Sections;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import javax.swing.JComponent;
import org.openide.windows.TopComponent;

/** Test-only door into the package-private activity bar and side bar for the e2e package. */
public final class ActivityBarAccess {

    private ActivityBarAccess() {
    }

    public static JComponent windowTab(String name, String windowId) {
        return new ActivityTab(new ActivityItem(name, "projects", null, windowId, null, null));
    }

    public static JComponent sideBarWindowTab(String name, String windowId) {
        return new ActivityTab(new ActivityItem(name, "debug", null, windowId, null, null, true));
    }

    public static JComponent viewTab(String name, String viewId) {
        return new ActivityTab(new ActivityItem(name, "search", viewId, null, null, null));
    }

    public static void findWindowsWith(Function<String, TopComponent> finder) {
        Windows.finder = finder;
    }

    public static void resetFinder() {
        Windows.finder = id -> org.openide.windows.WindowManager.getDefault().findTopComponent(id);
    }

    public static TopComponent newSideBar() {
        return new SideBar();
    }

    public static String sideBarId() {
        return SideBar.ID;
    }

    /** Replaces the real views (which need a running IDE) by simple test ones. */
    public static void useViews(String... ids) {
        SectionLayout.definitions = java.util.Map::of; // no IDE trees in tests
        SectionLayout.reset();
        SideBar.VIEWS.clear();
        SideBar.TITLES.clear();
        for (String id : ids) {
            Supplier<JComponent> factory = () -> new javax.swing.JLabel(id);
            SideBar.register(id, id.toUpperCase(), factory);
        }
    }

    public static List<String> shownViews(TopComponent sideBar) {
        return ((SideBar) sideBar).shownViews();
    }

    public static void toggle(String view) {
        SideBar.toggle(view);
    }

    public static void setOption(String key, boolean value) {
        Settings.prefs().putBoolean(key, value);
    }

    public static void clearOptions() throws Exception {
        Settings.prefs().clear();
    }

    public static String hoverOpens() {
        return Settings.HOVER_OPENS;
    }

    public static String multipleViews() {
        return Settings.MULTIPLE_VIEWS;
    }

    public static JComponent newBar() {
        return new ActivityBar();
    }

    public static List<String> order(JComponent bar) {
        return ((ActivityBar) bar).topOrder();
    }

    public static List<String> savedOrder() {
        return Settings.itemOrder();
    }

    public static JComponent topTab(JComponent bar, int index) {
        return (JComponent) ((ActivityBar) bar).top.getComponent(index);
    }

    public static JComponent sections(String... keysAndTitles) {
        Sections s = new Sections(true);
        for (int i = 0; i < keysAndTitles.length; i += 2) {
            s.add(keysAndTitles[i], keysAndTitles[i + 1], new javax.swing.JLabel(keysAndTitles[i + 1]), true);
        }
        return s;
    }

    public static boolean expanded(String key) {
        return Settings.expanded(key, true);
    }
}
