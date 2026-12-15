package io.github.chris2011.netbeans.plugins.vscodelook.contrib;

import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityItem;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.JComponent;
import javax.swing.JLabel;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.nodes.Node;
import org.openide.windows.TopComponent;

/**
 * Extension point for other plugins (see EXTENDING.md): entries in the layer folders {@value #ACTIVITY_BAR} and
 * {@value #EXPLORER_SECTIONS}. Other plugins need no dependency on this one: without it nobody reads these folders
 * and they keep their normal windows. An entry for a window whose plugin is not installed is skipped.
 */
public final class Contributions {

    static final String ACTIVITY_BAR = "VSCodeLook/ActivityBar";
    static final String EXPLORER_SECTIONS = "VSCodeLook/ExplorerSections";
    private static final Logger LOG = Logger.getLogger(Contributions.class.getName());

    /** An Explorer section contributed by another plugin. */
    public static final class Section {
        public final String key;
        public final String title;
        public final boolean expanded;
        /** Makes the content for one window (each window's side bar has its own). */
        public final Function<ProjectScope, JComponent> content;

        public Section(String key, String title, boolean expanded, Supplier<JComponent> content) {
            this(key, title, expanded, scope -> content.get());
        }

        public Section(String key, String title, boolean expanded, Function<ProjectScope, JComponent> content) {
            this.key = key;
            this.title = title;
            this.expanded = expanded;
            this.content = content;
        }
    }

    private Contributions() {
    }

    /**
     * Activity bar items in layer order. {@code topComponentId}: the plugin's window goes into the side bar column
     * (skipped when no such window is registered); otherwise {@code instanceCreate} makes a side bar view.
     * View factories are registered with {@code register} under "ext:&lt;file name&gt;".
     */
    public static List<ActivityItem> activityItems(FileObject config, ViewRegistry register) {
        List<ActivityItem> items = new ArrayList<>();
        FileObject folder = config.getFileObject(ACTIVITY_BAR);
        if (folder == null) {
            return items;
        }
        for (FileObject fo : FileUtil.getOrder(List.of(folder.getChildren()), false)) {
            String name = string(fo, "displayName", fo.getName());
            String icon = string(fo, "icon", "plugins");
            String window = string(fo, "topComponentId", null);
            if (window != null) {
                if (config.getFileObject("Windows2/Components/" + window + ".settings") == null
                        && config.getFileObject("Windows2/Components/" + window + ".wstcref") == null) {
                    continue; // the plugin with this window is not installed
                }
                items.add(new ActivityItem(name, icon, null, window, null, null, true));
            } else {
                String view = "ext:" + fo.getName();
                register.register(view, name, () -> component(fo));
                items.add(new ActivityItem(name, icon, view, null, null, null));
            }
        }
        return items;
    }

    /** Explorer sections in layer order; {@code instanceCreate} returns a JComponent or a Node (shown as tree). */
    public static List<Section> explorerSections(FileObject config) {
        List<Section> sections = new ArrayList<>();
        FileObject folder = config.getFileObject(EXPLORER_SECTIONS);
        if (folder == null) {
            return sections;
        }
        for (FileObject fo : FileUtil.getOrder(List.of(folder.getChildren()), false)) {
            sections.add(new Section("explorer.ext." + fo.getName(), string(fo, "displayName", fo.getName()),
                    Boolean.TRUE.equals(fo.getAttribute("expanded")), () -> component(fo)));
        }
        return sections;
    }

    /** The contributed component; a Node becomes a tree. Windows are not allowed here (use topComponentId). */
    static JComponent component(FileObject fo) {
        try {
            return toComponent(fo.getAttribute("instanceCreate"), fo.getPath());
        } catch (RuntimeException | LinkageError ex) {
            LOG.log(Level.INFO, "Contribution " + fo.getPath() + " failed", ex);
            return new JLabel("  " + fo.getPath() + ": failed");
        }
    }

    static JComponent toComponent(Object o, String path) {
        if (o instanceof TopComponent) {
            return new JLabel("  " + path + ": register windows with topComponentId");
        }
        if (o instanceof JComponent) {
            return (JComponent) o;
        }
        if (o instanceof Node) {
            return new NodeTree((Node) o);
        }
        return new JLabel("  " + path + ": no component");
    }

    private static String string(FileObject fo, String attr, String fallback) {
        Object v = fo.getAttribute(attr);
        return v instanceof String && !((String) v).isBlank() ? (String) v : fallback;
    }

    public interface ViewRegistry {
        void register(String id, String title, Supplier<JComponent> factory);
    }
}
