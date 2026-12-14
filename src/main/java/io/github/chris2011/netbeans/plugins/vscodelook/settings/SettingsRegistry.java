package io.github.chris2011.netbeans.plugins.vscodelook.settings;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * All user settings, grouped by category, in display order (SPEC.md 2e.3). Categories are the objects of
 * settings.json and the nodes of the tree in the options page. Other preference keys (expanded sections, order,
 * layout, selected repository) are UI state and go to the "state" object of settings.json.
 */
public final class SettingsRegistry {

    /** settings.json object for keys that are not settings. */
    public static final String STATE = "state";

    /** Category id to its title. */
    public static final Map<String, String> CATEGORIES = new LinkedHashMap<>();
    public static final List<SettingDef> ALL = new ArrayList<>();

    /** Choices of the terminal profile setting, filled by the terminal (detecting shells is slow). */
    public static Supplier<Map<String, String>> terminalProfiles = LinkedHashMap::new;

    static {
        CATEGORIES.put("sideBar", "Side Bar");
        CATEGORIES.put("titleBar", "Title Bar");
        CATEGORIES.put("keyboard", "Keyboard");
        CATEGORIES.put("projects", "Projects");
        CATEGORIES.put("terminal", "Terminal");

        bool("sideBar", Settings.HOVER_OPENS, false, "Hover Opens Views",
                "Hovering over an activity bar icon opens its view.");
        bool("sideBar", Settings.MULTIPLE_VIEWS, false, "Several Views at Once",
                "Show several side bar views stacked instead of one at a time.");
        bool("titleBar", Settings.BURGER_MENU, true, "Compact Menu",
                "All menus behind one ☰ button at the left of the title bar.");
        bool("keyboard", Settings.KEYS_VSCODE, true, "Palette Keys",
                "Ctrl+P (files), Ctrl+Shift+P (commands) and Ctrl+I (everywhere) open the palette.");
        bool("keyboard", Settings.KEYS_SHIFT_SHIFT, true, "Shift Shift",
                "Pressing Shift twice opens Search Everywhere.");
        Map<String, String> openIn = new LinkedHashMap<>();
        openIn.put("", "Ask");
        openIn.put("THIS_WINDOW", "This Window");
        openIn.put("NEW_WINDOW", "New Window");
        add(new SettingDef("projects", "openProjectChoice", "openProjectChoice", SettingDef.Type.CHOICE, "",
                "Open Project In", "Where Open Project opens a project while another one is open.", () -> openIn));
        add(new SettingDef("terminal", "defaultProfile", "terminal.defaultProfile", SettingDef.Type.CHOICE, "",
                "Default Profile", "The shell a new terminal starts with (empty: the first one found).", () -> {
                    Map<String, String> m = new LinkedHashMap<>();
                    m.put("", "Automatic");
                    terminalProfiles.get().forEach(m::put);
                    return m;
                }));
        add(new SettingDef("terminal", "sshHosts", "terminal.sshHosts", SettingDef.Type.TEXT, "",
                "SSH Hosts", "Remembered hosts (user@host, comma separated); each becomes a terminal profile.", null));
    }

    private SettingsRegistry() {
    }

    private static void bool(String category, String key, boolean def, String title, String description) {
        add(new SettingDef(category, key, key, SettingDef.Type.BOOLEAN, String.valueOf(def), title, description, null));
    }

    private static void add(SettingDef def) {
        ALL.add(def);
    }

    public static List<SettingDef> inCategory(String category) {
        List<SettingDef> list = new ArrayList<>();
        for (SettingDef d : ALL) {
            if (d.category.equals(category)) {
                list.add(d);
            }
        }
        return list;
    }

    public static SettingDef byKey(String key) {
        for (SettingDef d : ALL) {
            if (d.key.equals(key)) {
                return d;
            }
        }
        return null;
    }

    public static SettingDef byName(String category, String name) {
        for (SettingDef d : ALL) {
            if (d.category.equals(category) && d.name.equals(name)) {
                return d;
            }
        }
        return null;
    }
}
