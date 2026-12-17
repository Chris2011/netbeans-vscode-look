package io.github.chris2011.netbeans.plugins.vscodelook.project;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ProjectUtils;
import org.openide.filesystems.FileUtil;

/**
 * The projects opened last, newest first (Open Recent Project, start page): kept by this plugin in settings.json,
 * because NetBeans' own list ({@code RecentProjects}) is an API only for friend modules of {@code projectui}.
 */
final class RecentList {

    static final String PREF = "recentProjects";
    static final int MAX = 20;

    /** A recent project: its name when it was open, its folder. */
    static final class Entry {
        final String name;
        final File dir;

        Entry(String name, File dir) {
            this.name = name;
            this.dir = dir;
        }
    }

    private RecentList() {
    }

    /** The projects whose folders are still there, newest first. */
    static List<Entry> entries() {
        List<Entry> out = new ArrayList<>();
        for (String line : Settings.prefs().get(PREF, "").split("\n")) {
            int tab = line.indexOf('\t');
            if (tab > 0) {
                File dir = new File(line.substring(tab + 1));
                if (dir.isDirectory()) {
                    out.add(new Entry(line.substring(0, tab), dir));
                }
            }
        }
        return out;
    }

    static void record(Project p) {
        File dir = FileUtil.toFile(p.getProjectDirectory());
        if (dir != null) {
            record(ProjectUtils.getInformation(p).getDisplayName(), dir);
        }
    }

    /** {@code dir} becomes the newest; at most {@link #MAX} are kept. */
    static void record(String name, File dir) {
        List<String> lines = new ArrayList<>();
        lines.add(name.replace('\t', ' ').replace('\n', ' ') + "\t" + dir.getAbsolutePath());
        for (String line : Settings.prefs().get(PREF, "").split("\n")) {
            int tab = line.indexOf('\t');
            if (tab > 0 && !new File(line.substring(tab + 1)).equals(dir) && lines.size() < MAX) {
                lines.add(line);
            }
        }
        Settings.prefs().put(PREF, String.join("\n", lines));
    }
}
