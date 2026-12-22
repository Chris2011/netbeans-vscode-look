package io.github.chris2011.netbeans.plugins.vscodelook.palette.providers;

import static io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteProviders.fileActions;
import static io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteProviders.fileIcon;

import io.github.chris2011.netbeans.plugins.vscodelook.palette.FileIndex;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.Fuzzy;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.Palette;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteItem;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.RecentFiles;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;
import org.netbeans.api.project.FileOwnerQuery;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ProjectUtils;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.util.Lookup;
import org.openide.util.Utilities;

/**
 * Files (no prefix; SPEC.md 2z). Without a query the open and the recently closed ones. With one the open files, those of
 * the selected project, of the other projects, and closed ones from elsewhere, each in a section. What has the query as it
 * was typed in its name comes before what only has its letters: when there are such files, the rest is at the end.
 */
public final class FileProvider implements PaletteItem.Provider {

    static final String OPEN = "Open Editors";
    static final String CLOSED = "Recently Closed";
    static final String OTHER_PROJECTS = "Other Projects";
    static final String OTHER = "Other Files";
    static final String SIMILAR = "Similar Names";

    /** From here on a score says: the query as typed is in the name (with a slash in it: in the path). */
    static final int AS_TYPED = 1_000_000;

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

    /** A file that matches. */
    static final class Hit {
        final File file;
        final String name;
        /** As shown: project/folder/name, or the whole path. */
        final String path;

        Hit(File file, String name, String path) {
            this.file = file;
            this.name = name;
            this.path = path;
        }
    }

    @Override
    public List<PaletteItem> search(String query, int limit, BooleanSupplier cancelled) {
        ProjectScope scope = Palette.scope();
        List<File> open = RecentFiles.open(scope);
        List<File> closed = RecentFiles.closed(scope, open);
        List<PaletteItem> items = new ArrayList<>();
        if (query.isEmpty()) {
            open.forEach(f -> items.add(item(OPEN, hit(f), 0, "")));
            closed.forEach(f -> items.add(item(CLOSED, hit(f), 0, "")));
            return items;
        }
        FileIndex index = FileIndex.of(scope);
        FileIndex.Snapshot s = index.get();
        if (s.paths.length == 0) {
            s = index.fresh(); // first use: wait for the index (we are off the EDT)
        }
        String q = query.toLowerCase(Locale.ROOT).replace('\\', '/');
        Project selected = selectedProject(scope);
        String name = selected == null ? group() : ProjectUtils.getInformation(selected).getDisplayName();
        File dir = selected == null ? null : FileUtil.toFile(selected.getProjectDirectory());
        find(q, limit, open, closed, s, name, dir, cancelled)
                .forEach((section, hits) -> hits.forEach(h -> items.add(item(section, h.value, h.score, q))));
        return items;
    }

    /** The project of what is selected or edited, else the main project of the window; null: none. */
    private static Project selectedProject(ProjectScope scope) {
        Lookup selection = Utilities.actionsGlobalContext();
        Project p = selection.lookup(Project.class);
        if (p == null) {
            FileObject f = selection.lookup(FileObject.class);
            DataObject d = f != null ? null : selection.lookup(DataObject.class);
            f = d == null ? f : d.getPrimaryFile();
            p = f == null ? null : FileOwnerQuery.getOwner(f);
        }
        for (Project own : scope.projects()) {
            if (own.equals(p)) {
                return p;
            }
        }
        return scope.mainProject();
    }

    private static Hit hit(File f) {
        return new Hit(f, f.getName(), f.getPath().replace('\\', '/'));
    }

    /** The files that match by section, in the order shown. {@code q} is lower case with slashes. Empty when cancelled. */
    static Map<String, List<Fuzzy.Scored<Hit>>> find(String q, int limit, List<File> open, List<File> closed, FileIndex.Snapshot s,
            String selectedName, File selectedDir, BooleanSupplier cancelled) {
        Map<String, Fuzzy.TopN<Hit>> typed = new LinkedHashMap<>();
        Map<String, Fuzzy.TopN<Hit>> similar = new LinkedHashMap<>();
        for (String section : new String[] {OPEN, selectedName, OTHER_PROJECTS, OTHER}) {
            typed.put(section, new Fuzzy.TopN<>(limit));
            similar.put(section, new Fuzzy.TopN<>(limit));
        }
        Set<File> opened = new HashSet<>(open);
        Set<File> found = new HashSet<>(); // of the open and closed ones
        String in = selectedDir == null ? "" : selectedDir.getPath() + File.separator;
        for (int i = 0; i < s.paths.length; i++) {
            if ((i & 0x3FFF) == 0 && cancelled.getAsBoolean()) {
                return Map.of();
            }
            int score = score(q, s.names[i], s.namesLower[i], s.paths[i], s.lower[i]);
            if (score != Fuzzy.NO_MATCH) {
                File f = s.files[i];
                boolean isOpen = opened.contains(f);
                String section = isOpen ? OPEN : f.getPath().startsWith(in) ? selectedName : OTHER_PROJECTS;
                (score >= AS_TYPED ? typed : similar).get(section).offer(new Hit(f, s.names[i], s.paths[i]), score);
                if (isOpen || closed.contains(f)) {
                    found.add(f);
                }
            }
        }
        open.stream().filter(f -> !found.contains(f)).forEach(f -> offer(typed, similar, OPEN, hit(f), q));
        closed.stream().filter(f -> !found.contains(f)).forEach(f -> offer(typed, similar, OTHER, hit(f), q));
        Map<String, List<Fuzzy.Scored<Hit>>> out = sections(typed);
        if (out.isEmpty()) {
            return sections(similar);
        }
        List<Fuzzy.Scored<Hit>> rest = new ArrayList<>();
        similar.values().forEach(hits -> rest.addAll(hits.result()));
        int room = Math.min(rest.size(), limit - out.values().stream().mapToInt(List::size).sum());
        if (room > 0) {
            out.put(SIMILAR, rest.subList(0, room));
        }
        return out;
    }

    private static Map<String, List<Fuzzy.Scored<Hit>>> sections(Map<String, Fuzzy.TopN<Hit>> found) {
        Map<String, List<Fuzzy.Scored<Hit>>> out = new LinkedHashMap<>();
        found.forEach((section, hits) -> out.put(section, hits.result()));
        out.values().removeIf(List::isEmpty);
        return out;
    }

    /** A file of no project: its path from the root has nearly all letters, so it counts only as typed. */
    private static void offer(Map<String, Fuzzy.TopN<Hit>> typed, Map<String, Fuzzy.TopN<Hit>> similar, String section, Hit h, String q) {
        String path = q.indexOf('/') >= 0 ? h.path : h.name;
        int score = score(q, h.name, h.name.toLowerCase(Locale.ROOT), path, path.toLowerCase(Locale.ROOT));
        if (score < AS_TYPED && path != h.name) {
            return;
        }
        (score >= AS_TYPED ? typed : similar).get(section).offer(h, score);
    }

    /** The whole name (its extension may be missing) before its beginning, before a part of it, before only its letters. */
    static int score(String q, String name, String nameLower, String path, String pathLower) {
        boolean pathQuery = q.indexOf('/') >= 0;
        String text = pathQuery ? pathLower : nameLower;
        int at = text.indexOf(q);
        if (at >= 0) {
            int end = at + q.length();
            boolean start = at == 0 || pathQuery && text.charAt(at - 1) == '/';
            int rank = !start ? 2 : end < text.length() && text.charAt(end) != '.' ? 3 : 4;
            return rank * AS_TYPED - text.length(); // the shorter one first
        }
        int score = pathQuery ? Fuzzy.NO_MATCH : Fuzzy.score(q, name, nameLower, null);
        return score != Fuzzy.NO_MATCH ? score * 2 + 20 // a hit in the file name beats a hit spread over the path
                : Fuzzy.score(q, path, pathLower, null);
    }

    private static PaletteItem item(String section, Hit h, int score, String q) {
        String lower = h.name.toLowerCase(Locale.ROOT);
        int at = q.isEmpty() ? -1 : lower.indexOf(q);
        int[] marked = null;
        if (at >= 0) {
            marked = IntStream.range(at, at + q.length()).toArray();
        } else if (!q.isEmpty() && q.indexOf('/') < 0) {
            marked = new int[q.length()];
            if (Fuzzy.score(q, h.name, lower, marked) == Fuzzy.NO_MATCH) {
                marked = null;
            }
        }
        String dir = h.path.substring(0, Math.max(0, h.path.length() - h.name.length() - 1));
        return new PaletteItem(section, h.name, dir, "", score, marked, fileActions(h.file, h.path)).icon(fileIcon(h.file));
    }
}
