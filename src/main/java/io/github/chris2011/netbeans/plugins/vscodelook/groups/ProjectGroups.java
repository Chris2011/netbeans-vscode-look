package io.github.chris2011.netbeans.plugins.vscodelook.groups;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.WorkspaceColors;
import java.io.File;
import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;
import org.openide.util.NbPreferences;
import org.openide.util.Utilities;

/**
 * Named groups of projects with a color, like the tab groups of a browser (SPEC.md 2za). A project can be in several; the
 * workspace is no group but all open projects. NetBeans' groups have no public API and are one at a time for the whole IDE, so these are
 * our own, in settings.json; those made in NetBeans are taken over once.
 */
public final class ProjectGroups {

    /** One line for each group: name, color, folders, with tabs between. */
    public static final String KEY = "projectGroups";
    private static final String IMPORTED = "projectGroups.imported";

    /** A group. Its name tells it from the others. */
    public static final class Group {
        public final String name;
        /** #RRGGBB. */
        public final String color;
        public final Set<File> dirs;

        public Group(String name, String color, Collection<File> dirs) {
            this.name = name.replaceAll("\\s+", " ").trim();
            this.color = color;
            this.dirs = new LinkedHashSet<>(dirs);
        }
    }

    private ProjectGroups() {
    }

    public static List<Group> all() {
        return parse(Settings.prefs().get(KEY, ""));
    }

    static List<Group> parse(String s) {
        List<Group> out = new ArrayList<>();
        for (String line : s.split("\n")) {
            String[] f = line.split("\t");
            if (f.length > 1 && !f[0].isBlank() && f[1].matches("#[0-9a-fA-F]{6}")) {
                List<File> dirs = new ArrayList<>();
                Arrays.stream(f).skip(2).map(File::new).forEach(dirs::add);
                out.add(new Group(f[0], f[1], dirs));
            }
        }
        return out;
    }

    /** Null: there is none with this name. */
    public static Group get(String name) {
        return all().stream().filter(g -> g.name.equals(name)).findFirst().orElse(null);
    }

    /** Puts {@code group} in the place of {@code old} (its name before), or behind the others. */
    public static void save(String old, Group group) {
        List<Group> all = all();
        int at = 0;
        while (at < all.size() && !all.get(at).name.equals(old)) {
            at++;
        }
        if (at < all.size()) {
            all.set(at, group);
        } else {
            all.add(group);
        }
        store(all);
    }

    /** Its open projects stay open, in the workspace. */
    public static void delete(String name) {
        List<Group> all = all();
        all.removeIf(g -> g.name.equals(name));
        store(all);
    }

    /** A copy with a name and a color of its own; from then on the two have nothing to do with each other. */
    public static void duplicate(String name) {
        Group g = get(name);
        if (g != null) {
            String copy = name + " copy";
            for (int i = 2; get(copy) != null; i++) {
                copy = name + " copy " + i;
            }
            save(null, new Group(copy, freeColor(), g.dirs));
        }
    }

    /** Puts projects into a group, or takes them out. */
    public static void change(String name, Collection<File> dirs, boolean in) {
        Group g = get(name);
        if (g != null) {
            Set<File> now = new LinkedHashSet<>(g.dirs);
            if (in) {
                now.addAll(dirs);
            } else {
                now.removeAll(dirs);
            }
            save(name, new Group(name, g.color, now));
        }
    }

    private static void store(List<Group> all) {
        StringBuilder sb = new StringBuilder();
        for (Group g : all) {
            sb.append(sb.length() == 0 ? "" : "\n").append(g.name).append('\t').append(g.color);
            g.dirs.forEach(d -> sb.append('\t').append(d.getPath()));
        }
        Settings.prefs().put(KEY, sb.toString());
    }

    /** The first color no group has yet. */
    static String freeColor() {
        List<Group> all = all();
        return WorkspaceColors.THEMES.values().stream().filter(c -> all.stream().noneMatch(g -> g.color.equalsIgnoreCase(c)))
                .findFirst().orElse(WorkspaceColors.THEMES.values().iterator().next());
    }

    /** The groups made in NetBeans before (those of chosen projects), once. */
    public static void importOnce() {
        if (!Settings.prefs().getBoolean(IMPORTED, false)) {
            Settings.prefs().putBoolean(IMPORTED, true);
            try {
                String node = "org/netbeans/modules/projectui/groups";
                if (NbPreferences.root().nodeExists(node)) {
                    importFrom(NbPreferences.root().node(node));
                }
            } catch (BackingStoreException ex) {
                // unreadable: as if there were none
            }
        }
    }

    static void importFrom(Preferences groups) throws BackingStoreException {
        for (String id : groups.childrenNames()) {
            Preferences g = groups.node(id);
            String name = g.get("name", id);
            if ("adHoc".equals(g.get("kind", "")) && get(name) == null) {
                List<File> dirs = new ArrayList<>();
                for (String url : g.get("path", "").split(" ")) {
                    if (url.startsWith("file:")) {
                        dirs.add(Utilities.toFile(URI.create(url)));
                    }
                }
                save(null, new Group(name, freeColor(), dirs));
            }
        }
    }
}
