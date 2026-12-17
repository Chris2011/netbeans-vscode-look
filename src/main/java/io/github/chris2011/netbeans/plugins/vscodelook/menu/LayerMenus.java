package io.github.chris2011.netbeans.plugins.vscodelook.menu;

import java.awt.Component;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JSeparator;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;
import org.openide.awt.AcceleratorBinding;
import org.openide.awt.Actions;
import org.openide.awt.DynamicMenuContent;
import org.openide.awt.Mnemonics;
import org.openide.cookies.InstanceCookie;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataFolder;
import org.openide.loaders.DataObject;
import org.openide.loaders.DataShadow;
import org.openide.util.actions.Presenter;

/**
 * NetBeans' menus made anew from the {@code Menu/} folder of the layer, for a window of its own (a project window):
 * nothing is borrowed from the main window's menu bar. Each menu is filled when it opens, so it shows the actions and
 * dynamic entries of that moment. Entries that are one shared component are made anew from their action, or left out.
 */
public final class LayerMenus {

    private static final Logger LOG = Logger.getLogger(LayerMenus.class.getName());

    private LayerMenus() {
    }

    /**
     * The window's own action for an entry, or null for the entry's own: gets the file that defines the action (the
     * original of a shadow).
     */
    public interface OwnActions extends java.util.function.Function<FileObject, Action> {
    }

    /** The menus of the menu bar (File, Edit, ...); the bar's other entries (buttons, search box) are not menus. */
    public static List<JMenu> create(OwnActions own) {
        List<JMenu> out = new ArrayList<>();
        FileObject root = FileUtil.getConfigFile("Menu");
        for (FileObject fo : children(root)) {
            if (fo.isFolder()) {
                out.add(menu(fo, own));
            }
        }
        return out;
    }

    public static List<FileObject> children(FileObject folder) {
        return folder == null ? List.of() : FileUtil.getOrder(Arrays.asList(folder.getChildren()), false);
    }

    /** One menu of the bar (a folder of {@code Menu/}), filled when it opens. */
    public static JMenu menu(FileObject folder, OwnActions own) {
        JMenu m = new JMenu();
        Mnemonics.setLocalizedText(m, DataFolder.findFolder(folder).getNodeDelegate().getDisplayName());
        m.addMenuListener(new MenuListener() {
            @Override
            public void menuSelected(MenuEvent e) {
                fill(m.getPopupMenu(), folder, own);
            }

            @Override
            public void menuDeselected(MenuEvent e) {
            }

            @Override
            public void menuCanceled(MenuEvent e) {
            }
        });
        return m;
    }

    /** The entries of {@code folder}, without separators at the ends or twice in a row. */
    static void fill(JPopupMenu popup, FileObject folder, OwnActions own) {
        popup.removeAll();
        for (FileObject fo : children(folder)) {
            if (fo.isFolder()) {
                popup.add(menu(fo, own));
                continue;
            }
            try {
                entries(fo, own).forEach(popup::add);
            } catch (Exception | LinkageError ex) { // one broken entry must not cost the menu its others
                LOG.log(Level.FINE, "Menu entry not usable: " + fo.getPath(), ex);
            }
        }
        tidy(popup);
    }

    private static List<Component> entries(FileObject fo, OwnActions own) throws Exception {
        DataObject d = DataObject.find(fo);
        FileObject definition = d instanceof DataShadow ? ((DataShadow) d).getOriginal().getPrimaryFile() : fo;
        Action mine = own == null ? null : own.apply(definition);
        if (mine != null) {
            AcceleratorBinding.setAccelerator(mine, definition);
            JMenuItem item = new JMenuItem();
            Actions.connect(item, mine, false);
            return List.of(item);
        }
        InstanceCookie ic = d.getLookup().lookup(InstanceCookie.class);
        Class<?> type = ic == null ? null : ic.instanceClass();
        if (type == null) {
            return List.of();
        }
        if (JSeparator.class.isAssignableFrom(type)) {
            return List.of(new JPopupMenu.Separator());
        }
        Object o = own == null ? ic.instanceCreate() : instanceOf(own, definition, ic);
        if (o instanceof Action) {
            AcceleratorBinding.setAccelerator((Action) o, definition); // the shortcut of the keymap, as in NetBeans' menus
        }
        Component item = o instanceof Presenter.Menu ? ((Presenter.Menu) o).getMenuPresenter()
                : o instanceof Component ? (Component) o : null;
        List<Component> presenters = item instanceof DynamicMenuContent
                ? List.of(((DynamicMenuContent) item).getMenuPresenters()) : item == null ? List.of() : List.of(item);
        List<Component> out = new ArrayList<>();
        for (Component c : presenters) {
            if (c.getParent() == null) {
                out.add(c);
            } else if (o instanceof Action && !(c instanceof JMenu)) { // another menu's item (shared): anew
                JMenuItem fresh = new JMenuItem();
                Actions.connect(fresh, (Action) o, false);
                out.add(fresh);
            } // never taken away from another menu
        }
        if (presenters.isEmpty() && item == null && o instanceof Action) {
            JMenuItem fresh = new JMenuItem();
            Actions.connect(fresh, (Action) o, false);
            out.add(fresh);
        }
        return out;
    }

    /** Actions made for a window's menus, kept while its menus are (the layer makes some anew on every call). */
    private static final java.util.Map<OwnActions, java.util.Map<String, Object>> MADE = new java.util.WeakHashMap<>();

    /**
     * The entry's object for a window's own menus: one made anew by the layer ({@code instanceCreate}), so its menu
     * items are this window's (NetBeans' own items of an action, e.g. Open Recent File, are one component); the shared
     * instance where the layer does not make new ones.
     */
    private static Object instanceOf(OwnActions own, FileObject definition, InstanceCookie ic) throws Exception {
        java.util.Map<String, Object> made = MADE.computeIfAbsent(own, k -> new java.util.HashMap<>());
        Object o = made.get(definition.getPath());
        if (o == null) {
            o = definition.getAttribute("instanceCreate");
            if (o == null) {
                o = ic.instanceCreate();
            }
            made.put(definition.getPath(), o);
        }
        return o;
    }

    private static void tidy(JPopupMenu popup) {
        boolean lastSeparator = true; // none at the top
        for (Component c : popup.getComponents()) {
            boolean separator = c instanceof JSeparator;
            if (separator && lastSeparator) {
                popup.remove(c);
                continue;
            }
            if (!separator && !c.isVisible()) {
                continue;
            }
            lastSeparator = separator;
        }
        int n = popup.getComponentCount();
        if (n > 0 && popup.getComponent(n - 1) instanceof JSeparator) {
            popup.remove(n - 1);
        }
    }

    /** Texts of a menu's entries (tests, E2E). */
    public static List<String> texts(JMenu menu) {
        List<String> out = new ArrayList<>();
        for (Component c : menu.getPopupMenu().getComponents()) {
            out.add(c instanceof JSeparator ? "-" : c instanceof JMenuItem ? ((JMenuItem) c).getText()
                    : c instanceof JComponent ? c.getClass().getSimpleName() : "?");
        }
        return out;
    }
}
