package io.github.chris2011.netbeans.plugins.vscodelook.palette;

import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.beans.PropertyChangeListener;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/** The files that are open in editors, the last used first, and those closed last, also before the last start (SPEC.md 2z). */
public final class RecentFiles {

    private static final String CLOSED = "recentlyClosed";
    /** Not in a file name on Windows; elsewhere such a file is only not remembered. */
    private static final String SEPARATOR = "|";
    private static final int MAX = 20;

    /** The file of each editor: a closed one may no longer tell it. */
    private static final Map<TopComponent, File> FILES = new WeakHashMap<>();
    private static final LinkedHashSet<File> USED = new LinkedHashSet<>();

    private static final PropertyChangeListener WINDOWS = e -> {
        if (!(e.getNewValue() instanceof TopComponent)) {
            return;
        }
        TopComponent tc = (TopComponent) e.getNewValue();
        if (TopComponent.Registry.PROP_ACTIVATED.equals(e.getPropertyName())) {
            used(tc);
        } else if (TopComponent.Registry.PROP_TC_CLOSED.equals(e.getPropertyName())) {
            File f = file(tc);
            if (f != null) {
                closed(f);
            }
        }
    };

    private RecentFiles() {
    }

    public static void install() {
        uninstall();
        TopComponent.getRegistry().addPropertyChangeListener(WINDOWS);
        used(TopComponent.getRegistry().getActivated());
    }

    public static void uninstall() {
        TopComponent.getRegistry().removePropertyChangeListener(WINDOWS);
    }

    private static synchronized void used(TopComponent tc) {
        File f = file(tc);
        if (f != null) {
            FILES.put(tc, f);
            USED.remove(f);
            USED.add(f);
        }
    }

    private static synchronized File file(TopComponent tc) {
        DataObject dob = tc == null || !WindowManager.getDefault().isEditorTopComponent(tc) ? null : tc.getLookup().lookup(DataObject.class);
        File f = dob == null ? null : FileUtil.toFile(dob.getPrimaryFile());
        return f != null ? f : FILES.get(tc);
    }

    private static synchronized void closed(File f) {
        List<String> all = paths();
        all.remove(f.getPath());
        all.add(0, f.getPath());
        Settings.prefs().put(CLOSED, String.join(SEPARATOR, all.subList(0, Math.min(MAX, all.size()))));
    }

    private static List<String> paths() {
        return Arrays.stream(Settings.prefs().get(CLOSED, "").split(Pattern.quote(SEPARATOR)))
                .filter(p -> !p.isEmpty()).collect(Collectors.toCollection(ArrayList::new));
    }

    /** The files of the window's editors, the last used first. */
    public static List<File> open(ProjectScope scope) {
        LinkedHashSet<File> open = new LinkedHashSet<>();
        for (TopComponent tc : TopComponent.getRegistry().getOpened()) {
            File f = file(tc);
            if (f != null && scope.contains(f)) {
                open.add(f);
            }
        }
        List<File> used;
        synchronized (RecentFiles.class) {
            used = new ArrayList<>(USED);
        }
        List<File> out = new ArrayList<>(open);
        out.sort(Comparator.comparingInt((File f) -> -used.indexOf(f))); // not used since the start: last
        return out;
    }

    /** The files closed last that still exist and are not among the {@code open} ones. */
    public static List<File> closed(ProjectScope scope, List<File> open) {
        return paths().stream().map(File::new).filter(f -> !open.contains(f) && f.isFile() && scope.contains(f))
                .collect(Collectors.toList());
    }
}
