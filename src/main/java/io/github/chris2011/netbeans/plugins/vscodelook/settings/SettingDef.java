package io.github.chris2011.netbeans.plugins.vscodelook.settings;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * One user setting, described once (SPEC.md 2e.3): the options page, settings.json and the palette toggles are built
 * from it. {@code key} is the preference key; in settings.json the setting is {@code name} inside its category.
 */
public final class SettingDef {

    public enum Type { BOOLEAN, CHOICE, TEXT }

    public final String category;
    public final String name;
    public final String key;
    public final Type type;
    public final String defaultValue;
    public final String title;
    public final String description;
    /** CHOICE: value to label, in display order (may change at runtime, e.g. terminal profiles). */
    private final Supplier<Map<String, String>> choices;

    SettingDef(String category, String name, String key, Type type, String defaultValue, String title,
            String description, Supplier<Map<String, String>> choices) {
        this.category = category;
        this.name = name;
        this.key = key;
        this.type = type;
        this.defaultValue = defaultValue;
        this.title = title;
        this.description = description;
        this.choices = choices;
    }

    public Map<String, String> choices() {
        return choices == null ? new LinkedHashMap<>() : choices.get();
    }

    /** The current value (default when not set). */
    public String value() {
        return Settings.prefs().get(key, defaultValue);
    }

    public boolean isModified() {
        return !defaultValue.equals(value());
    }

    /** Stores {@code value}; the default value removes the key, as if never set. */
    public void set(String value) {
        if (value == null || value.equals(defaultValue)) {
            Settings.prefs().remove(key);
        } else {
            Settings.prefs().put(key, value);
        }
    }

    /** Text the search matches: title, description, category and key. */
    public String searchText() {
        return (title + " " + description + " " + category + " " + key).toLowerCase(java.util.Locale.ROOT);
    }
}
