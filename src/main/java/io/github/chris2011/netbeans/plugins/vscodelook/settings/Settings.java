package io.github.chris2011.netbeans.plugins.vscodelook.settings;

import java.util.Arrays;
import java.util.List;
import java.util.prefs.Preferences;

/** User options (Tools &gt; Options &gt; Appearance &gt; VS Code Look, settings.json) and remembered UI state. */
public final class Settings {

    public static final String HOVER_OPENS = "hoverOpens";
    public static final String MULTIPLE_VIEWS = "multipleViews";
    public static final String ITEM_ORDER = "itemOrder";
    public static final String KEYS_VSCODE = "keysVsCode";
    public static final String KEYS_SHIFT_SHIFT = "keysShiftShift";
    public static final String BURGER_MENU = "burgerMenu";

    private Settings() {
    }

    /** Stored in config/VSCodeLook/settings.json (SPEC.md 2e.3). */
    public static Preferences prefs() {
        return JsonPreferences.get();
    }

    public static boolean hoverOpens() {
        return prefs().getBoolean(HOVER_OPENS, false);
    }

    /** Ctrl+P, Ctrl+Shift+P and Ctrl+I open the palette (on unless switched off). */
    public static boolean keysVsCode() {
        return prefs().getBoolean(KEYS_VSCODE, true);
    }

    /** Shift pressed twice opens Search Everywhere (on unless switched off). */
    public static boolean keysShiftShift() {
        return prefs().getBoolean(KEYS_SHIFT_SHIFT, true);
    }

    /** The menus sit behind one burger button (VS Code's compact menu); on by default. */
    public static boolean burgerMenu() {
        return prefs().getBoolean(BURGER_MENU, true);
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

    public static boolean expanded(String section, boolean byDefault) {
        return prefs().getBoolean("expanded." + section, byDefault);
    }

    public static void setExpanded(String section, boolean expanded) {
        prefs().putBoolean("expanded." + section, expanded);
    }
}
