package io.github.chris2011.netbeans.plugins.vscodelook.palette.providers;

import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityHost;
import io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.Palette;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteItem;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import java.util.List;
import java.util.function.BooleanSupplier;
import javax.swing.Action;
import static io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteProviders.*;
/** '%' text in files, handed to the side bar's Search view; also offered at the end of "everywhere". */
public final class TextProvider implements PaletteItem.Provider {
    @Override
    public String group() {
        return "Text";
    }

    @Override
    public char prefix() {
        return '%';
    }

    @Override
    public boolean everywhere() {
        return true;
    }

    @Override
    public List<PaletteItem> search(String query, int limit, BooleanSupplier cancelled) {
        if (query.isBlank()) {
            return List.of();
        }
        ProjectScope scope = Palette.scope();
        return List.of(new PaletteItem(group(), "Search “" + query + "” in files", "Side Bar › Search", "",
                0, null, List.of(new PaletteItem.Action("Search", () -> {
                    ActivityHost host = scope.host();
                    if (host != null) {
                        host.searchFor(query);
                    } else {
                        SideBar.searchFor(query);
                    }
                })))
                .icon(ActivityIcons.text("search", 18)));
    }
}
