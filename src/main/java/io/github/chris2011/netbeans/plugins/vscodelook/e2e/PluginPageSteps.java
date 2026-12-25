package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.plugins.PluginModel;
import io.github.chris2011.netbeans.plugins.vscodelook.plugins.PluginPage;
import io.github.chris2011.netbeans.plugins.vscodelook.plugins.PluginsView;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import org.openide.windows.Mode;
import org.openide.windows.WindowManager;

/** The page a click on a plugin opens, with the downloads and the order of the lists. */
final class PluginPageSteps extends E2ESupport {

    Boolean page() throws Exception {
        SideBar.show("plugins", false);
        PluginsView view = onEdt(PluginsView::instance);
        waitFor(() -> view.shown.installed.stream().anyMatch(p -> ViewSteps.SELF.equals(p.codeName)));
        Settings.prefs().put("plugins.sort", "downloads");
        try {
            onEdt(() -> {
                view.reload(true);
                return null;
            });
            if (!waitFor(() -> rows(view.availablePanel) > 5)) {
                return null; // no catalog
            }
            String own = onEdt(() -> open(view, view.installedPanel, ViewSteps.SELF));
            snapshotRaw("plugins-page-installed.png");
            if (!own.contains("Disable") || !own.contains("Delete") || own.contains("Install,")) {
                throw new AssertionError("page of an installed plugin: " + own);
            }
            boolean counted = false;
            for (int i = 0; i < 4 && !counted; i++) { // the portal answers page by page
                counted = waitFor(() -> open(view, view.availablePanel, null).contains("downloads"));
            }
            String other = onEdt(() -> open(view, view.availablePanel, null) + " " + view.page.getToolTipText());
            snapshotRaw("plugins-page.png");
            if (!counted || !other.startsWith("Install,") || onEdt(() -> WindowManager.getDefault().findMode(view.page)
                    != WindowManager.getDefault().findMode("editor"))) {
                throw new AssertionError("page of a plugin to install: " + other + ", counted " + counted);
            }
            String most = first(view, "downloads");
            String byName = first(view, "name");
            if (most.equals(byName)) {
                throw new AssertionError("first by downloads and by name: " + most);
            }
            first(view, "downloads");
            switchTheme();
            snapshotRaw("plugins-page-other-theme.png");
            switchTheme();
            return inProjectWindow();
        } finally {
            Settings.prefs().remove("plugins.sort");
            onEdt(() -> {
                view.render();
                return view.page == null || view.page.close();
            });
        }
    }

    /** The page of the first plugin to install with the lists in this order. */
    private static String first(PluginsView view, String order) throws Exception {
        Settings.prefs().put("plugins.sort", order);
        return onEdt(() -> {
            view.render();
            view.availablePanel.validate();
            open(view, view.availablePanel, null);
            return view.page.getToolTipText();
        });
    }

    /** The page of a project window's view opens there. */
    private Boolean inProjectWindow() throws Exception {
        Set<String> known = onEdt(() -> new HashSet<>(ProjectWindows.windows().keySet()));
        onEdt(() -> {
            ProjectWindows.openEmpty();
            return null;
        });
        String id = waitForValue(() -> onEdt(() -> ProjectWindows.windows().keySet().stream().filter(m -> !known.contains(m))
                .findFirst().orElse("")), m -> !m.isEmpty());
        try {
            Mode mode = WindowManager.getDefault().findMode(id);
            waitFor(() -> scope(mode) != null);
            PluginsView view = onEdt(() -> PluginsView.of(scope(mode)));
            waitFor(() -> !view.shown.installed.isEmpty());
            onEdt(() -> {
                view.openPage(view.shown.installed.get(0));
                return null;
            });
            boolean there = waitFor(() -> view.page.isShowing() && WindowManager.getDefault().findMode(view.page) == mode);
            snapshot(ViewModeSteps.window(id), "plugins-page-project.png");
            if (!there) {
                throw new AssertionError("in " + onEdt(() -> WindowManager.getDefault().findMode(view.page)) + ", not in the project window");
            }
            return true;
        } finally {
            onEdt(() -> {
                ProjectWindows.closeWindow(id);
                return null;
            });
        }
    }

    private static ProjectScope scope(Mode mode) {
        return ProjectScope.windows().values().stream().filter(s -> s != ProjectScope.MAIN && s.editors() == mode).findFirst().orElse(null);
    }

    private static int rows(Container panel) {
        JList<?> list = find(panel, JList.class);
        return list == null ? 0 : list.getModel().getSize();
    }

    /** Clicks the name of a plugin (null: of the first); the buttons and texts of the page then. On the EDT. */
    private static String open(PluginsView view, Container panel, String codeName) {
        JList<?> list = find(panel, JList.class);
        int row = 0;
        while (codeName != null && !codeName.equals(((PluginModel.Entry) list.getModel().getElementAt(row)).codeName)) {
            row++;
        }
        Rectangle r = list.getCellBounds(row, row);
        for (int id : new int[] {MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED, MouseEvent.MOUSE_CLICKED}) {
            list.dispatchEvent(new MouseEvent(list, id, System.currentTimeMillis(), 0, r.x + 20, r.y + 8, 1, false, MouseEvent.BUTTON1));
        }
        return labels(view.page);
    }

    private static String labels(PluginPage page) {
        List<String> out = new ArrayList<>();
        collect(page, out);
        return String.join(", ", out);
    }

    private static void collect(Container c, List<String> out) {
        for (Component x : c.getComponents()) {
            if (x.isVisible() && x instanceof JButton && x.getName() != null) {
                out.add(0, x.getName());
            } else if (x instanceof JLabel && ((JLabel) x).getText() != null) {
                out.add(((JLabel) x).getText());
            } else if (x instanceof Container) {
                collect((Container) x, out);
            }
        }
    }
}
