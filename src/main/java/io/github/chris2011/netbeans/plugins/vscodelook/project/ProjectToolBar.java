package io.github.chris2011.netbeans.plugins.vscodelook.project;

import io.github.chris2011.netbeans.plugins.vscodelook.menu.BurgerMenu;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteSearchBox;
import java.awt.Component;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.Action;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JSeparator;
import javax.swing.JToolBar;
import org.openide.awt.Actions;
import org.openide.awt.Toolbar;
import org.openide.awt.ToolbarPool;
import org.openide.cookies.InstanceCookie;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.loaders.DataShadow;
import org.openide.util.actions.Presenter;

/**
 * The tool bars of a project window: those visible in the main window, built from the same {@code Toolbars/} folder
 * of the layer. A component can only be in one window, so buttons are made anew from the actions; entries that are
 * one shared component get one of this window: the configuration box ({@link ConfigBox}, for this window's project)
 * and the memory bar ({@link MemoryMeter}); others are left out.
 */
final class ProjectToolBar {

    private static final Logger LOG = Logger.getLogger(ProjectToolBar.class.getName());

    private ProjectToolBar() {
    }

    /** Null when the main window shows no tool bar. */
    static JComponent create(ProjectScope scope) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        for (Toolbar main : ToolbarPool.getDefault().getToolbars()) {
            FileObject folder = main.isShowing() ? FileUtil.getConfigFile("Toolbars/" + main.getName()) : null;
            JToolBar bar = folder == null ? null : copy(folder, scope);
            if (bar != null && bar.getComponentCount() > 0) {
                row.add(bar);
            }
        }
        return row.getComponentCount() == 0 ? null : row;
    }

    private static JToolBar copy(FileObject folder, ProjectScope scope) {
        JToolBar bar = new JToolBar();
        bar.setFloatable(false);
        boolean shared = false;
        for (FileObject fo : FileUtil.getOrder(Arrays.asList(folder.getChildren()), false)) {
            if (fo.getName().endsWith("ActiveConfigAction")) { // NetBeans' box is one component, for the main project
                bar.add(new ConfigBox(scope));
                continue;
            }
            try {
                InstanceCookie ic = fo.isFolder() ? null : DataObject.find(fo).getLookup().lookup(InstanceCookie.class);
                Class<?> type = ic == null ? null : ic.instanceClass();
                if (type == null) {
                    continue;
                }
                if (JSeparator.class.isAssignableFrom(type)) {
                    bar.addSeparator();
                } else if (Action.class.isAssignableFrom(type)) {
                    Component c = button((Action) ic.instanceCreate());
                    if (c != null) {
                        bar.add(c);
                    } else {
                        shared = true;
                    }
                } else {
                    shared = true; // a component of the main window's tool bar
                }
            } catch (Exception | LinkageError ex) { // one broken entry must not cost the window its tool bar
                LOG.log(Level.FINE, "Tool bar entry not usable: " + fo.getPath(), ex);
            }
        }
        if (shared && "Memory".equals(folder.getName())) {
            bar.add(new MemoryMeter());
        }
        return bar;
    }

    /**
     * What other plugins put into the menu bar itself (e.g. a run button): made anew from the {@code Menu/} folder of
     * the layer. NetBeans' menus are in the burger menu; burger and search box are added by the window.
     */
    static List<Component> menuBarExtras() {
        List<Component> out = new ArrayList<>();
        FileObject menu = FileUtil.getConfigFile("Menu");
        for (FileObject fo : FileUtil.getOrder(Arrays.asList(menu == null ? new FileObject[0] : menu.getChildren()), false)) {
            try {
                DataObject d = fo.isFolder() ? null : DataObject.find(fo);
                FileObject original = d instanceof DataShadow ? ((DataShadow) d).getOriginal().getPrimaryFile() : fo;
                Object o = d == null ? null : original.getAttribute("instanceCreate"); // a new one on every call
                Component c = o instanceof Presenter.Toolbar ? ((Presenter.Toolbar) o).getToolbarPresenter()
                        : o instanceof Presenter.Menu ? ((Presenter.Menu) o).getMenuPresenter()
                        : o instanceof Component ? (Component) o : null;
                if (c != null && c.getParent() == null && !(c instanceof Box.Filler) && !(c instanceof BurgerMenu)
                        && !(c instanceof PaletteSearchBox)) {
                    out.add(c);
                }
            } catch (Exception | LinkageError ex) {
                LOG.log(Level.FINE, "Menu bar entry not usable: " + fo.getPath(), ex);
            }
        }
        return out;
    }

    private static Component button(Action a) {
        if (a instanceof Presenter.Toolbar) {
            Component c = ((Presenter.Toolbar) a).getToolbarPresenter();
            return c == null || c.getParent() != null ? null : c; // the main window's own component
        }
        JButton b = new JButton();
        b.putClientProperty("PreferredIconSize", ToolbarPool.getDefault().getPreferredIconSize());
        b.setFocusable(false);
        Actions.connect(b, a);
        return b;
    }
}
