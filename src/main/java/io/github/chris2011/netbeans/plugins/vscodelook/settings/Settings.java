package io.github.chris2011.netbeans.plugins.vscodelook.settings;

import java.util.Arrays;
import java.util.List;
import java.util.prefs.Preferences;

/** User options (Tools &gt; Options &gt; Appearance &gt; VS Code Look, settings.json) and remembered UI state. */
public final class Settings {

    public static final String MULTIPLE_VIEWS = "multipleViews";
    public static final String ITEM_ORDER = "itemOrder";
    public static final String HIDDEN_ITEMS = "hiddenItems";
    public static final String KEYS_VSCODE = "keysVsCode";
    public static final String KEYS_SHIFT_SHIFT = "keysShiftShift";
    /** How the title bar shows the menus: {@link #MENU_BURGER}, {@link #MENU_OVERFLOW} or {@link #MENU_FULL}. */
    public static final String MENU = "menu";
    public static final String MENU_BURGER = "burger";
    public static final String MENU_OVERFLOW = "overflow";
    public static final String MENU_FULL = "full";

    private Settings() {
    }

    /** Stored in config/VSCodeLook/settings.json (SPEC.md 2e.3). */
    public static Preferences prefs() {
        return JsonPreferences.get();
    }

    /** Ctrl+P, Ctrl+Shift+P and Ctrl+I open the palette (on unless switched off). */
    public static boolean keysVsCode() {
        return prefs().getBoolean(KEYS_VSCODE, true);
    }

    /** Shift pressed twice opens Search Everywhere (on unless switched off). */
    public static boolean keysShiftShift() {
        return prefs().getBoolean(KEYS_SHIFT_SHIFT, true);
    }

    /** One of the MENU_ values; all menus behind one burger button (VS Code's compact menu) by default. */
    public static String menu() {
        return prefs().get(MENU, MENU_BURGER);
    }

    public static boolean multipleViews() {
        return prefs().getBoolean(MULTIPLE_VIEWS, false);
    }

    /** Saved order of activity bar items (icon names); empty when never reordered. */
    public static List<String> itemOrder() {
        String value = prefs().get(ITEM_ORDER, "");
        return value.isEmpty() ? List.of() : Arrays.asList(value.split(","));
    }

    public static void setItemOrder(List<String> order) {
        prefs().put(ITEM_ORDER, String.join(",", order));
    }

    /** Keys of the items the activity bar does not show. */
    public static List<String> hiddenItems() {
        String value = prefs().get(HIDDEN_ITEMS, "");
        return value.isEmpty() ? List.of() : Arrays.asList(value.split(","));
    }

    public static void setHidden(String item, boolean hidden) {
        List<String> all = new java.util.ArrayList<>(hiddenItems());
        all.remove(item);
        if (hidden) {
            all.add(item);
        }
        prefs().put(HIDDEN_ITEMS, String.join(",", all));
    }

    public static boolean expanded(String section, boolean byDefault) {
        return prefs().getBoolean("expanded." + section, byDefault);
    }

    public static void setExpanded(String section, boolean expanded) {
        prefs().putBoolean("expanded." + section, expanded);
    }
}
