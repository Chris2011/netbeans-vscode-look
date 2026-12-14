package io.github.chris2011.netbeans.plugins.vscodelook.palette.providers;

import io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteItem;
import io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalPanel;
import io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalProfiles;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import javax.swing.Action;
import static io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteProviders.*;
/** Terminal commands ('>'): new terminal per profile, split, kill, toggle. */
public final class TerminalProvider implements PaletteItem.Provider {
    @Override
    public String group() {
        return "Terminal";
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
        javax.swing.Icon icon = ActivityIcons.text("terminal", 18);
        List<PaletteItem> all = new ArrayList<>();
        all.add(new PaletteItem(group(), "Terminal: Create New Terminal", "", "Ctrl+Shift+`", 0, null, List.of(
                new PaletteItem.Action("Create", () -> TerminalPanel.openIn(TerminalPanel.defaultDir())))).icon(icon));
        for (TerminalProfiles.Profile p : TerminalProfiles.all()) {
            all.add(new PaletteItem(group(), "Terminal: Create New Terminal (" + p.name + ")", "", "", 0, null, List.of(
                    new PaletteItem.Action("Create", () -> {
                        TerminalPanel panel = TerminalPanel.get();
                        if (panel != null) {
                            panel.newTerminal(p, TerminalPanel.defaultDir());
                        }
                    }))).icon(icon));
        }
        all.add(new PaletteItem(group(), "Terminal: Split Terminal", "", "", 0, null, List.of(new PaletteItem.Action("Split", () -> {
            TerminalPanel panel = TerminalPanel.get();
            if (panel != null) {
                panel.split();
            }
        }))).icon(icon));
        all.add(new PaletteItem(group(), "Terminal: Rename", "", "F2", 0, null, List.of(new PaletteItem.Action("Rename", () -> {
            TerminalPanel panel = TerminalPanel.get();
            if (panel != null && panel.focused() != null) {
                panel.askRename(panel.focused());
            }
        }))).icon(icon));
        all.add(new PaletteItem(group(), "Terminal: Kill the Active Terminal", "", "", 0, null, List.of(new PaletteItem.Action("Kill", () -> {
            TerminalPanel panel = TerminalPanel.get();
            if (panel != null) {
                panel.kill(panel.focused());
            }
        }))).icon(icon));
        all.add(new PaletteItem(group(), "View: Toggle Terminal", "", "Ctrl+`", 0, null, List.of(
                new PaletteItem.Action("Toggle", TerminalPanel::toggle))).icon(icon));
        return filter(all, query, limit);
    }
}
