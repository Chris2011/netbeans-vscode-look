package io.github.chris2011.netbeans.plugins.vscodelook.palette.providers;

import io.github.chris2011.netbeans.plugins.vscodelook.palette.CommandIndex;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.Fuzzy;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteItem;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import javax.swing.Action;
import org.netbeans.api.options.OptionsDisplayer;
import static io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteProviders.*;
/** All options panels ('>' too, as VS Code lists "Preferences: ..." among its commands). */
public final class OptionProvider implements PaletteItem.Provider {
    @Override
    public String group() {
        return "Preferences";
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
        String q = query.toLowerCase(Locale.ROOT);
        Fuzzy.TopN<CommandIndex.Option> top = new Fuzzy.TopN<>(limit);
        for (CommandIndex.Option o : CommandIndex.options()) {
            int score = q.isEmpty() ? 0 : Fuzzy.score(q, o.label(), o.lower, null);
            if (score == Fuzzy.NO_MATCH && !q.isEmpty() && o.keywords.toLowerCase(Locale.ROOT).contains(q)) {
                score = 1; // found by one of the panel's keywords
            }
            top.offer(o, score);
        }
        List<PaletteItem> items = new ArrayList<>();
        for (Fuzzy.Scored<CommandIndex.Option> hit : top.result()) {
            CommandIndex.Option o = hit.value;
            int[] pos = q.isEmpty() ? null : new int[q.length()];
            if (pos != null && Fuzzy.score(q, o.label(), o.lower, pos) == Fuzzy.NO_MATCH) {
                pos = null;
            }
            items.add(new PaletteItem(group(), o.label(), "Tools › Options", "", hit.score, pos, List.of(
                    new PaletteItem.Action("Open", () -> OptionsDisplayer.getDefault().open(o.path)),
                    new PaletteItem.Action("Copy Options Path", () -> copy(o.path)))).icon(resourceIcon(o.iconBase)));
        }
        return items;
    }
}
