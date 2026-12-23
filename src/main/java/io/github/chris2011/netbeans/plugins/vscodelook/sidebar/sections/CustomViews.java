package io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections;

import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityItem;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Views the user made by dragging a section onto the activity bar (VS Code: a view dropped there becomes a view
 * container of its own): an icon of its own on the bar, with the icon of the group the section came from, the
 * section's title, and that section in its side bar view. More sections can be dragged in; a view whose last section
 * leaves goes away. Kept in the settings: {@code customViews} (ids), {@code customView.<id>.title / .icon}.
 */
public final class CustomViews {

    static final String PREFIX = "custom.";
    private static final String LIST = "customViews";

    private CustomViews() {
    }

    static List<String> ids() {
        String v = Settings.prefs().get(LIST, "");
        return v.isBlank() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(v.split(",")));
    }

    private static String title(String id) {
        return Settings.prefs().get("customView." + id + ".title", id.substring(PREFIX.length()));
    }

    private static String icon(String id) {
        return Settings.prefs().get("customView." + id + ".icon", "files");
    }

    /** Makes the side bar know the saved views (startup). */
    public static void registerAll() {
        for (String id : ids()) {
            if (!SideBar.VIEWS.containsKey(id)) {
                SideBar.register(id, title(id), () -> null); // only movable sections
            }
        }
    }

    /** Their activity bar items, in creation order. */
    public static List<ActivityItem> items() {
        List<ActivityItem> out = new ArrayList<>();
        for (String id : ids()) {
            out.add(new ActivityItem(title(id), icon(id), id, null, null, null));
        }
        return out;
    }

    /**
     * Section {@code key} dropped on the activity bar: a new view with it, the icon of its group (the view it lives
     * in now, else its home). Returns the view id.
     */
    public static String create(String key, String groupIcon) {
        String title = sectionTitle(key);
        String id = PREFIX + key;
        for (int n = 2; SideBar.VIEWS.containsKey(id); n++) { // that one has other sections by now
            id = PREFIX + key + "." + n;
        }
        List<String> ids = ids();
        ids.add(id);
        Settings.prefs().put(LIST, String.join(",", ids));
        Settings.setHidden(id, false); // one of this name may have been before
        Settings.prefs().put("customView." + id + ".title", title);
        Settings.prefs().put("customView." + id + ".icon", groupIcon == null ? "files" : groupIcon);
        SideBar.register(id, title, () -> null);
        SectionLayout.move(key, id, 0);
        io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar.itemsChanged();
        return id;
    }

    /** Views without sections go (after a section moved out). */
    static void prune() {
        List<String> ids = ids();
        boolean changed = false;
        for (String id : new ArrayList<>(ids)) {
            if (SideBar.VIEWS.containsKey(id) && SectionLayout.keys(id).isEmpty()) {
                ids.remove(id);
                SideBar.VIEWS.remove(id);
                SideBar.TITLES.remove(id);
                Settings.prefs().remove("customView." + id + ".title");
                Settings.prefs().remove("customView." + id + ".icon");
                Settings.prefs().remove("sections." + id);
                changed = true;
            }
        }
        if (changed) {
            Settings.prefs().put(LIST, String.join(",", ids));
            io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar.itemsChanged();
        }
    }

    /** The title of a movable section (its definition's, without counts). */
    private static String sectionTitle(String key) {
        io.github.chris2011.netbeans.plugins.vscodelook.contrib.Contributions.Section s = SectionLayout.section(key);
        return s == null ? key : s.title;
    }
}
