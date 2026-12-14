package io.github.chris2011.netbeans.plugins.vscodelook.palette.providers;

import io.github.chris2011.netbeans.plugins.vscodelook.palette.Palette;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteItem;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import javax.swing.Action;
import static io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteProviders.*;
/** '?' lists the prefixes. */
public final class HelpProvider implements PaletteItem.Provider {
    static final String[][] PREFIXES = {
        {"", "Go to File"},
        {">", "Show and Run Commands, Preferences, Views"},
        {"#", "Go to Java Type or Symbol"},
        {":", "Go to Line in the Editor"},
        {"%", "Search Text in Files"},
        {"?", "Help"},
    };

    @Override
    public String group() {
        return "Help";
    }

    @Override
    public char prefix() {
        return '?';
    }

    @Override
    public boolean everywhere() {
        return false;
    }

    @Override
    public List<PaletteItem> search(String query, int limit, BooleanSupplier cancelled) {
        List<PaletteItem> items = new ArrayList<>();
        for (String[] p : PREFIXES) {
            String prefix = p[0];
            items.add(new PaletteItem(group(), (prefix.isEmpty() ? "…" : prefix) + "  " + p[1], "", "", 0, null,
                    List.of(new PaletteItem.Action("Use", () -> Palette.retype(prefix)))));
        }
        return items;
    }
}
