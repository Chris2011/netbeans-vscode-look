package io.github.chris2011.netbeans.plugins.vscodelook.palette.providers;

import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityHost;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityItem;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar;
import io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.Palette;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteItem;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.JsonPreferences;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.SettingDef;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.SettingsRegistry;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.ColorThemes;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import javax.swing.Action;
import org.netbeans.api.options.OptionsDisplayer;
import org.openide.cookies.OpenCookie;
import org.openide.loaders.DataObject;
import static io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteProviders.*;
/** Side bar views, windows and the plugin's own settings. */
public final class ViewProvider implements PaletteItem.Provider {
    @Override
    public String group() {
        return "Views";
    }

    @Override
    public char prefix() {
        return '>';
    }

    @Override
    public boolean everywhere() {
        return true;
    }

    @Override
    public List<PaletteItem> search(String query, int limit, BooleanSupplier cancelled) {
        List<PaletteItem> all = new ArrayList<>();
        ProjectScope scope = Palette.scope();
        for (ActivityItem item : ActivityBar.items()) {
            all.add(new PaletteItem(group(), "View: " + item.name, "Activity Bar", "", 0, null,
                    List.of(new PaletteItem.Action("Show", () -> {
                        ActivityHost host = scope.host(); // the window the palette was opened in
                        ActivityBar.activate(item, host != null ? host : this);
                    })))
                    .icon(ActivityIcons.text(item.icon, 18)));
        }
        for (SettingDef d : SettingsRegistry.ALL) { // every setting with fixed choices toggles in place
            if (d.key.equals(ColorThemes.KEY)) { // too many for a row
                if (!query.isEmpty()) {
                    d.choices().forEach((id, name) -> all.add(new PaletteItem(group(), "Color Theme: " + name, "VS Code Look", "", 0, null,
                            List.of(new PaletteItem.Action("Use", () -> d.set(id)))).icon(ActivityIcons.text("settings", 18))));
                }
            } else if (d.type != SettingDef.Type.TEXT) {
                all.add(setting(SettingsRegistry.CATEGORIES.get(d.category) + ": " + d.title, toggle(d)));
            }
        }
        javax.swing.Icon gear = ActivityIcons.text("settings", 18);
        all.add(new PaletteItem(group(), "Preferences: Open VS Code Look Settings", "Tools \u203a Options", "", 0, null,
                List.of(new PaletteItem.Action("Open", () -> io.github.chris2011.netbeans.plugins.vscodelook.options.OptionsWindow
                        .open("Appearance/VSCodeLook")))).icon(gear));
        all.add(new PaletteItem(group(), "Preferences: Open Classic NetBeans Options", "NetBeans' own dialog", "", 0, null,
                List.of(new PaletteItem.Action("Open", () -> io.github.chris2011.netbeans.plugins.vscodelook.options.OptionsWindow.openClassic())))
                .icon(gear));
        all.add(new PaletteItem(group(), "Theme: Reinstall VS Code Look Theme", "applies after a restart", "", 0, null,
                List.of(new PaletteItem.Action("Reinstall", io.github.chris2011.netbeans.plugins.vscodelook.theme.ThemeInstaller::reinstall)))
                .icon(gear));
        all.add(new PaletteItem(group(), "Preferences: Open VS Code Look Settings (JSON)", JsonPreferences.PATH, "", 0, null,
                List.of(new PaletteItem.Action("Open", ViewProvider::openJson))).icon(gear));
        return filter(all, query, limit);
    }

    private PaletteItem setting(String label, PaletteItem.Toggle toggle) {
        return PaletteItem.toggle(group(), "Preferences: " + label, "VS Code Look", toggle, ActivityIcons.text("settings", 18));
    }

    /** The setting's values as palette states: Off/On, or the choices in their order. */
    public static PaletteItem.Toggle toggle(SettingDef d) {
        List<String> values = d.type == SettingDef.Type.BOOLEAN ? List.of("false", "true") : new ArrayList<>(d.choices().keySet());
        List<String> labels = d.type == SettingDef.Type.BOOLEAN ? List.of("Off", "On") : new ArrayList<>(d.choices().values());
        return new PaletteItem.Toggle(labels, () -> Math.max(0, values.indexOf(d.value())), i -> d.set(values.get(i)));
    }

    /** settings.json in the editor. */
    public static void openJson() {
        try {
            org.openide.loaders.DataObject.find(JsonPreferences.get().file()).getLookup()
                    .lookup(org.openide.cookies.OpenCookie.class).open();
        } catch (Exception ex) {
            java.util.logging.Logger.getLogger(ViewProvider.class.getName()).log(java.util.logging.Level.INFO, null, ex);
        }
    }
}
