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
/** All actions of the IDE ('>'). */
public final class CommandProvider implements PaletteItem.Provider {
    @Override
    public String group() {
        return "Commands";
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
        Fuzzy.TopN<CommandIndex.Command> top = new Fuzzy.TopN<>(limit);
        for (CommandIndex.Command c : CommandIndex.commands()) {
            String label = c.label();
            int score = q.isEmpty() ? 0 : Fuzzy.score(q, label, c.lower, null);
            top.offer(c, q.isEmpty() && c.menu.isEmpty() ? Fuzzy.NO_MATCH : score);
        }
        if (cancelled.getAsBoolean()) {
            return List.of();
        }
        List<PaletteItem> items = new ArrayList<>();
        for (Fuzzy.Scored<CommandIndex.Command> hit : top.result()) {
            CommandIndex.Command c = hit.value;
            String label = c.label();
            int[] pos = q.isEmpty() ? null : new int[q.length()];
            if (pos != null) {
                Fuzzy.score(q, label, c.lower, pos);
            }
            items.add(new PaletteItem(group(), label, c.menu, c.shortcut, hit.score, pos, List.of(
                    new PaletteItem.Action("Run", () -> runAction(c.path)),
                    new PaletteItem.Action("Assign Keyboard Shortcut…",
                            () -> OptionsDisplayer.getDefault().open(OptionsDisplayer.KEYMAPS)),
                    new PaletteItem.Action("Copy Command Name", () -> copy(c.name)))).icon(resourceIcon(c.iconBase)));
        }
        return items;
    }
}
