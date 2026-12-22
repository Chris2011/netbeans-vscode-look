package io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections;

import io.github.chris2011.netbeans.plugins.vscodelook.contrib.Contributions;
import io.github.chris2011.netbeans.plugins.vscodelook.explorer.ExplorerViews;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import javax.swing.JComponent;
import org.openide.filesystems.FileUtil;

/**
 * Which side bar view shows which movable section, in which order (SPEC.md 2.3b). Sections are dragged within a
 * view or into another one, like VS Code's views. A section knows its home view; the user's placement is stored per
 * view under {@code sections.<view>}. A section in no stored list (new, or a newly installed plugin) is in its home.
 */
public final class SectionLayout {

    /** Home view to its sections, in default order. Replaced by tests. */
    public static Supplier<Map<String, List<Contributions.Section>>> definitions = SectionLayout::builtIns;

    private static Map<String, Contributions.Section> byKey;
    private static Map<String, String> homes;

    /** The sections of one window. */
    private static final class Shown {
        /** One content component per section, reused wherever the section is shown (keeps tree state when moved). */
        final Map<String, JComponent> contents = new HashMap<>();
        /** Titles set at runtime (counts, branch), by key. */
        final Map<String, String> titles = new HashMap<>();
        /** The section showing each key right now (a key is in one view at a time). */
        final Map<String, Section> live = new HashMap<>();
    }

    private static final Map<ProjectScope, Shown> SHOWN = new HashMap<>();

    private static synchronized Shown shown(ProjectScope scope) {
        return SHOWN.computeIfAbsent(scope, s -> new Shown());
    }

    /** The contents of all sections there are, also of those not shown now. */
    public static synchronized List<JComponent> contents() {
        List<JComponent> out = new ArrayList<>();
        SHOWN.values().forEach(s -> out.addAll(s.contents.values()));
        return out;
    }

    /** A project window closed: its sections go. */
    public static synchronized void forget(ProjectScope scope) {
        SHOWN.remove(scope);
    }

    private SectionLayout() {
    }

    static { // the header actions of the built-in sections (SPEC.md 2j)
        io.github.chris2011.netbeans.plugins.vscodelook.explorer.ExplorerHeaderActions.register();
        io.github.chris2011.netbeans.plugins.vscodelook.scm.ScmHeaderActions.register();
        io.github.chris2011.netbeans.plugins.vscodelook.plugins.PluginsHeaderActions.register();
    }

    private static Map<String, List<Contributions.Section>> builtIns() {
        Map<String, List<Contributions.Section>> map = new LinkedHashMap<>();
        List<Contributions.Section> explorer = new ArrayList<>();
        explorer.add(new Contributions.Section("explorer.projects", "Projects", true,
                scope -> new NodeTree(ExplorerViews.projectsRoot(true, scope))));
        explorer.add(new Contributions.Section("explorer.groups", "Project Groups", false,
                scope -> new NodeTree(io.github.chris2011.netbeans.plugins.vscodelook.groups.GroupNodes.root(scope))));
        explorer.add(new Contributions.Section("explorer.files", "Files", false,
                scope -> new NodeTree(ExplorerViews.projectsRoot(false, scope))));
        explorer.add(new Contributions.Section("explorer.favorites", "Favorites", false,
                ExplorerViews::favorites));
        explorer.addAll(Contributions.explorerSections(FileUtil.getConfigRoot()));
        map.put("explorer", explorer);
        map.put("services", List.of(new Contributions.Section("services.nodes", "Services", true, () -> ExplorerViews.services())));
        map.put("navigator", List.of(new Contributions.Section("navigator.symbols", "Navigator", true,
                scope -> new io.github.chris2011.netbeans.plugins.vscodelook.navigator.NavigatorView(scope))));
        // Source Control and Plugins: their controllers fill fixed panels, so the sections can live in any view
        List<Contributions.Section> scm = new ArrayList<>(List.of(
                new Contributions.Section("scm.repositories", "Repositories", true,
                        scope -> io.github.chris2011.netbeans.plugins.vscodelook.scm.ScmView.of(scope).repositoriesPanel),
                new Contributions.Section("scm.changes", "Changes", true,
                        scope -> io.github.chris2011.netbeans.plugins.vscodelook.scm.ScmView.of(scope).changesPanel)));
        if (Settings.prefs().getBoolean(io.github.chris2011.netbeans.plugins.vscodelook.scm.GraphView.SHOWN, true)) {
            scm.add(new Contributions.Section("scm.graph", "Graph", true,
                    scope -> io.github.chris2011.netbeans.plugins.vscodelook.scm.ScmView.of(scope).graph));
        }
        map.put("scm", scm);
        map.put("plugins", List.of(
                new Contributions.Section("plugins.updates", "Updates", true,
                        scope -> io.github.chris2011.netbeans.plugins.vscodelook.plugins.PluginsView.of(scope).updatesPanel),
                new Contributions.Section("plugins.installed", "Installed", true,
                        scope -> io.github.chris2011.netbeans.plugins.vscodelook.plugins.PluginsView.of(scope).installedPanel),
                new Contributions.Section("plugins.available", "Available", true,
                        scope -> io.github.chris2011.netbeans.plugins.vscodelook.plugins.PluginsView.of(scope).availablePanel)));
        map.put(io.github.chris2011.netbeans.plugins.vscodelook.debug.DebugView.ID,
                io.github.chris2011.netbeans.plugins.vscodelook.debug.DebugView.sections());
        return map;
    }

    private static synchronized void load() {
        if (byKey == null) {
            byKey = new LinkedHashMap<>();
            homes = new HashMap<>();
            definitions.get().forEach((home, list) -> list.forEach(s -> {
                byKey.put(s.key, s);
                homes.put(s.key, home);
            }));
        }
    }

    /** Forget definitions and contents (tests, plugin changes). */
    public static synchronized void reset() {
        byKey = null;
        SHOWN.clear();
    }

    static boolean isMovable(String key) {
        load();
        return byKey.containsKey(key);
    }

    static Contributions.Section section(String key) {
        load();
        return byKey.get(key);
    }

    /** The movable sections of a view, in the user's order. */
    static List<String> keys(String view) {
        load();
        List<String> list = new ArrayList<>(stored(view));
        list.removeIf(k -> !byKey.containsKey(k));
        for (String key : byKey.keySet()) {
            if (view.equals(homes.get(key)) && placedIn(key) == null) {
                list.add(key);
            }
        }
        return list;
    }

    /** The view whose stored list has the key, or null (then it is in its home). */
    private static String placedIn(String key) {
        for (String view : SideBar.VIEWS.keySet()) {
            if (stored(view).contains(key)) {
                return view;
            }
        }
        return null;
    }

    /** The view a section is shown in. */
    public static String viewOf(String key) {
        load();
        String placed = placedIn(key);
        return placed != null ? placed : homes.get(key);
    }

    private static List<String> stored(String view) {
        String v = Settings.prefs().get("sections." + view, "");
        return v.isBlank() ? List.of() : Arrays.asList(v.split(","));
    }

    /**
     * Moves a section to {@code view} at {@code index} (position among the view's movable sections as shown,
     * the section itself included; larger than the count appends). Saves every view's list and updates the side bar.
     */
    public static void move(String key, String view, int index) {
        load();
        if (!byKey.containsKey(key) || !SideBar.VIEWS.containsKey(view)) {
            return;
        }
        Map<String, List<String>> lists = new LinkedHashMap<>();
        for (String v : SideBar.VIEWS.keySet()) {
            lists.put(v, keys(v)); // materialize, so nothing falls back to its home afterwards
        }
        List<String> target = lists.get(view);
        int from = target.indexOf(key);
        int at = Math.max(0, Math.min(index, target.size()));
        if (from >= 0 && from < at) {
            at--;
        }
        lists.values().forEach(l -> l.remove(key));
        target.add(Math.min(at, target.size()), key);
        lists.forEach((v, l) -> Settings.prefs().put("sections." + v, String.join(",", l)));
        CustomViews.prune(); // a view of its own whose last section left goes
        SideBar.sectionsMoved();
    }

    /** A view as a stack: its own content first (fixed, e.g. the Source Control view), then its movable sections. */
    public static Sections compose(String view, String title, JComponent own) {
        return compose(view, title, own, ProjectScope.MAIN);
    }

    /** The same for one window's side bar: the user's layout is the same in all windows, the contents are its own. */
    public static Sections compose(String view, String title, JComponent own, ProjectScope scope) {
        Shown in = shown(scope);
        Sections stack = new Sections(true, view);
        if (own != null) {
            stack.add("view." + view, title, own, true);
        }
        for (String key : keys(view)) {
            Contributions.Section s = byKey.get(key);
            // collapsed sections get their content when first expanded (startup)
            boolean open = Settings.expanded(key, s.expanded);
            JComponent content = in.contents.get(key);
            if (content == null) { // not computeIfAbsent: making it may set titles
                content = open ? s.content.apply(scope) : new LazyContent(() -> s.content.apply(scope));
                in.contents.put(key, content);
            }
            String shown = in.titles.getOrDefault(key, s.title);
            Section section = FIXED_HEIGHT.contains(key) ? stack.addFixed(key, shown, content, s.expanded)
                    : stack.add(key, shown, content, s.expanded);
            in.live.put(key, section);
            HeaderActions actions = HeaderActions.forKey(key, scope);
            if (actions != null) {
                section.header.setActions(actions);
            }
        }
        return stack;
    }

    /** Opens a section (its view is shown in that window) with enough room; its content, null when it is not there. */
    public static JComponent open(ProjectScope scope, String key) {
        Section s = shown(scope).live.get(key);
        if (s == null) {
            return null;
        }
        if (s.getParent() instanceof Sections) {
            ((Sections) s.getParent()).reveal(s);
        }
        return s.content instanceof LazyContent ? ((LazyContent) s.content).realize() : s.content;
    }

    /** Sections that keep their preferred height (short lists above long ones). */
    static final java.util.Set<String> FIXED_HEIGHT = java.util.Set.of("scm.repositories");

    /** Changes a section's title in a window (e.g. "Installed  12", "Changes  repo \u2387 main"). Call on the EDT. */
    public static void retitle(ProjectScope scope, String key, String title) {
        Shown in = shown(scope);
        in.titles.put(key, title);
        Section s = in.live.get(key);
        if (s != null) {
            s.setTitle(title);
        }
    }
}
