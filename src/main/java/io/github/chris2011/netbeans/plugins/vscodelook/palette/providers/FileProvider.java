package io.github.chris2011.netbeans.plugins.vscodelook.palette.providers;

import io.github.chris2011.netbeans.plugins.vscodelook.palette.FileIndex;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.Fuzzy;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.Palette;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteItem;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;
import static io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteProviders.*;
/** Files of the window's projects (no prefix); with an empty query the open editors. */
public final class FileProvider implements PaletteItem.Provider {
    @Override
    public String group() {
        return "Files";
    }

    @Override
    public char prefix() {
        return 0;
    }

    @Override
    public boolean everywhere() {
        return true;
    }

    @Override
    public List<PaletteItem> search(String query, int limit, BooleanSupplier cancelled) {
        if (query.isEmpty()) {
            return openEditors();
        }
        FileIndex index = FileIndex.of(Palette.scope());
        FileIndex.Snapshot s = index.get();
        if (s.paths.length == 0) {
            s = index.fresh(); // first use: wait for the index (we are off the EDT)
        }
        String q = query.toLowerCase(Locale.ROOT).replace('\\', '/');
        boolean pathQuery = q.indexOf('/') >= 0;
        Fuzzy.TopN<Integer> top = new Fuzzy.TopN<>(limit);
        for (int i = 0; i < s.paths.length; i++) {
            if ((i & 0x3FFF) == 0 && cancelled.getAsBoolean()) {
                return List.of();
            }
            int score = Fuzzy.NO_MATCH;
            if (!pathQuery) {
                int name = Fuzzy.score(q, s.names[i], s.namesLower[i], null);
                if (name != Fuzzy.NO_MATCH) {
                    score = name * 2 + 20; // a hit in the file name beats a hit spread over the path
                }
            }
            if (score == Fuzzy.NO_MATCH) {
                score = Fuzzy.score(q, s.paths[i], s.lower[i], null);
            }
            top.offer(i, score);
        }
        List<PaletteItem> items = new ArrayList<>();
        for (Fuzzy.Scored<Integer> hit : top.result()) {
            int i = hit.value;
            int[] pos = new int[q.length()];
            boolean inName = !pathQuery && Fuzzy.score(q, s.names[i], s.namesLower[i], pos) != Fuzzy.NO_MATCH;
            String dir = s.paths[i].substring(0, Math.max(0, s.nameStart[i] - 1));
            items.add(new PaletteItem(group(), s.names[i], dir, "", hit.score, inName ? pos : null,
                    fileActions(s.files[i], s.paths[i])).icon(fileIcon(s.files[i])));
        }
        return items;
    }

    private List<PaletteItem> openEditors() {
        List<PaletteItem> items = new ArrayList<>();
        ProjectScope scope = Palette.scope();
        for (TopComponent tc : TopComponent.getRegistry().getOpened()) {
            DataObject dob = tc.getLookup().lookup(DataObject.class);
            File f = dob == null ? null : FileUtil.toFile(dob.getPrimaryFile());
            if (f != null && scope.contains(f) && WindowManager.getDefault().isEditorTopComponent(tc)) {
                items.add(new PaletteItem("Open Editors", f.getName(), f.getParent(), "", 0, null,
                        fileActions(f, f.getPath())).icon(fileIcon(f)));
            }
        }
        return items;
    }
}
