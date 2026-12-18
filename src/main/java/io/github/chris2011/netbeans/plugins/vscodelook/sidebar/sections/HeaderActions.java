package io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections;

import io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import java.awt.Component;
import java.awt.event.ActionEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;
import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.Icon;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.util.ContextAwareAction;
import org.openide.util.Lookup;

/**
 * The actions of a section header (like VS Code's view title actions): icon buttons shown while the mouse is over
 * the open section, and a "..." button whose menu holds the rest. Registered per section key by the feature that
 * owns the section; menu entries are {@link Action}s (a {@link org.openide.util.actions.Presenter.Menu} brings its own
 * menu), ready menu items, or {@link #SEPARATOR}; {@code null} entries (an action of a module that is not installed)
 * are left out.
 */
public final class HeaderActions {

    /** Icon buttons, left to right. */
    public final List<Action> inline;
    /** The "..." menu, built when it opens; null: no "..." button. */
    public final Supplier<List<Object>> more;

    public HeaderActions(List<Action> inline, Supplier<List<Object>> more) {
        this.inline = inline;
        this.more = more;
    }

    /** A separator in a menu (never two in a row or at an end). */
    public static final Object SEPARATOR = new Object();

    private static final Map<String, Function<ProjectScope, HeaderActions>> REGISTRY = new ConcurrentHashMap<>();

    public static void register(String key, Supplier<HeaderActions> actions) {
        register(key, scope -> actions.get());
    }

    /** Actions on what the section shows in its window. */
    public static void register(String key, Function<ProjectScope, HeaderActions> actions) {
        REGISTRY.put(key, actions);
    }

    /** The actions of a section; trees of other modules in the explorer get "Collapse All". */
    static HeaderActions forKey(String key, ProjectScope scope) {
        Function<ProjectScope, HeaderActions> s = REGISTRY.get(key);
        if (s != null) {
            return s.apply(scope);
        }
        return key.startsWith("explorer.") || key.startsWith("services.")
                ? new HeaderActions(List.of(collapseAll()), null) : null;
    }

    // ---- building blocks ----------------------------------------------------------------------------

    /** Same action with an icon of this plugin for the header button; null stays null. */
    public static Action withIcon(Action a, String icon) {
        if (a != null) {
            a.putValue(Action.SMALL_ICON, ActivityIcons.text(icon, 16));
        }
        return a;
    }

    /** The entries without the missing ones (for inline buttons). */
    public static List<Action> present(Action... actions) {
        List<Action> out = new ArrayList<>();
        for (Action a : actions) {
            if (a != null) {
                out.add(a);
            }
        }
        return out;
    }

    /** An action with a name (tooltip, menu text) and an icon of this plugin (null: none). */
    public static Action action(String name, String icon, Runnable run) {
        Action a = new AbstractAction(name) {
            @Override
            public void actionPerformed(ActionEvent e) {
                run.run();
            }
        };
        if (icon != null) {
            a.putValue(Action.SMALL_ICON, ActivityIcons.text(icon, 16));
        }
        return a;
    }

    /** A submenu; entries as in {@link #more}. Empty submenus are left out by the menu. */
    public static JMenu submenu(String title, Object... entries) {
        JMenu menu = new JMenu(title);
        fill(menu, java.util.Arrays.asList(entries));
        return menu;
    }

    /** One choice of a "Sort By" group. */
    public static JRadioButtonMenuItem choice(String label, boolean selected, Runnable choose) {
        JRadioButtonMenuItem item = new JRadioButtonMenuItem(label, selected);
        item.addActionListener(e -> choose.run());
        return item;
    }

    /** Puts entries into a menu or popup: actions, items, {@link #SEPARATOR}; null entries are left out. */
    public static void fill(java.awt.Container menu, List<Object> entries) {
        List<Component> items = new ArrayList<>();
        boolean separator = false;
        for (Object o : entries) {
            if (o == SEPARATOR) {
                separator = !items.isEmpty();
                continue;
            }
            Component c = o == null ? null : o instanceof Action ? item((Action) o) : (Component) o;
            if (c == null) {
                continue;
            }
            if (c instanceof JMenu && ((JMenu) c).getMenuComponentCount() == 0) {
                continue;
            }
            if (separator) {
                items.add(new javax.swing.JPopupMenu.Separator());
                separator = false;
            }
            items.add(c);
        }
        items.forEach(menu::add);
    }

    private static JMenuItem item(Action a) {
        if (a instanceof org.openide.util.actions.Presenter.Menu) { // e.g. Open Recent Project, Project Groups
            return ((org.openide.util.actions.Presenter.Menu) a).getMenuPresenter();
        }
        JMenuItem item = new JMenuItem(a);
        Object name = a.getValue(Action.NAME);
        if (name != null) {
            item.setText(String.valueOf(name).replace("&", "")); // NetBeans names mark the mnemonic with "&"
        }
        item.setIcon(null); // menus without icons, like VS Code
        return item;
    }

    /** Collapses the tree of the section the clicked button belongs to. */
    public static Action collapseAll() {
        return new AbstractAction("Collapse All") {
            {
                putValue(Action.SMALL_ICON, ActivityIcons.text("collapse-all", 16));
            }

            @Override
            public void actionPerformed(ActionEvent e) {
                Section s = e.getSource() instanceof Component
                        ? (Section) SwingUtilities.getAncestorOfClass(Section.class, (Component) e.getSource()) : null;
                JTree tree = s == null ? null : tree(s.content);
                if (tree != null) {
                    for (int i = tree.getRowCount() - 1; i >= 0; i--) {
                        tree.collapseRow(i);
                    }
                }
            }
        };
    }

    private static JTree tree(Component c) {
        if (c instanceof JTree) {
            return (JTree) c;
        }
        if (c instanceof java.awt.Container) {
            for (Component child : ((java.awt.Container) c).getComponents()) {
                JTree t = tree(child);
                if (t != null) {
                    return t;
                }
            }
        }
        return null;
    }

    /**
     * An action NetBeans registers under {@code Actions/<category>/<instance>.instance} (any category), with the
     * label {@code label}; given a context, the action works on it (e.g. a Git action on a repository).
     * Null when the module is not installed.
     */
    public static Action layer(String instance, String label, Lookup context) {
        FileObject actions = FileUtil.getConfigFile("Actions");
        if (actions == null) {
            return null;
        }
        for (FileObject category : actions.getChildren()) {
            FileObject f = category.getFileObject(instance + ".instance");
            if (f != null) {
                Action a = FileUtil.getConfigObject(f.getPath(), Action.class);
                if (a == null) {
                    return null;
                }
                Action shown = context != null && a instanceof ContextAwareAction
                        ? ((ContextAwareAction) a).createContextAwareInstance(context) : a;
                return label == null ? shown : relabel(shown, label);
            }
        }
        return null;
    }

    private static Action relabel(Action a, String label) {
        return new AbstractAction(label) {
            @Override
            public void actionPerformed(ActionEvent e) {
                a.actionPerformed(new ActionEvent(e.getSource(), e.getID(), e.getActionCommand()));
            }

            @Override
            public boolean isEnabled() {
                return a.isEnabled();
            }
        };
    }

    /** "Sort By" choices of a setting: {@code values[i]} labelled {@code labels[i]}. */
    public static JMenu sortBy(String current, String[] values, String[] labels, java.util.function.Consumer<String> set) {
        JMenu menu = new JMenu("Sort By");
        javax.swing.ButtonGroup group = new javax.swing.ButtonGroup();
        for (int i = 0; i < values.length; i++) {
            String v = values[i];
            JRadioButtonMenuItem item = choice(labels[i], v.equals(current), () -> set.accept(v));
            group.add(item);
            menu.add(item);
        }
        return menu;
    }

    /** Icon of an action as shown on a header button. */
    static Icon icon(Action a) {
        Object icon = a.getValue(Action.SMALL_ICON);
        return icon instanceof Icon ? (Icon) icon : ActivityIcons.text("more", 16);
    }
}
