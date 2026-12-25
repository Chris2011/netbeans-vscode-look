package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.plugins.PluginCell;
import io.github.chris2011.netbeans.plugins.vscodelook.plugins.PluginModel;
import io.github.chris2011.netbeans.plugins.vscodelook.plugins.PluginsView;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import java.awt.Dialog;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.MouseEvent;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractButton;
import javax.swing.JLabel;
import javax.swing.JList;
import org.netbeans.api.autoupdate.OperationContainer;
import org.netbeans.api.autoupdate.OperationSupport;
import org.netbeans.api.autoupdate.UpdateManager;
import org.netbeans.api.autoupdate.UpdateUnit;

/** "Disable" and "Delete" in the Plugins view, and the restart of the IDE that finishes them. */
final class PluginRestartSteps extends E2ESupport {

    /** The IDE restarts itself with the same arguments: the same step then finds this file and looks at the outcome. */
    private final File changed = new File(new File(System.getProperty(E2EScenario.PROP)).getParentFile(), "changed-plugins.txt");
    boolean restarting;

    Boolean stay() throws Exception {
        if (changed.exists()) {
            List<String> names = Files.readAllLines(changed.toPath());
            UpdateUnit off = unit(names.get(0));
            UpdateUnit gone = unit(names.get(1));
            boolean disabled = off != null && off.getInstalled() != null && !off.getInstalled().isEnabled();
            boolean deleted = gone == null || gone.getInstalled() == null;
            if (!disabled || !deleted) {
                throw new AssertionError(names + ": disabled " + disabled + ", deleted " + deleted);
            }
            return true;
        }
        SideBar.show("plugins", false);
        PluginsView view = onEdt(PluginsView::instance);
        List<String> names = twoPlugins();
        if (names.size() < 2) {
            return null;
        }
        String[] actions = {"Disable", "Delete"};
        for (int i = 0; i < 2; i++) {
            String name = names.get(i);
            if (!waitFor(() -> action(view, name, "Disable") != null && action(view, name, "Delete") != null)) {
                throw new AssertionError(name + " has no Disable and Delete: " + view.status.getText());
            }
            if (i == 0) {
                snapshotRaw("plugins-actions.png");
            }
            click(view, name, actions[i]);
            if (!waitFor(PluginRestartSteps::confirm)) {
                throw new AssertionError(actions[i] + " did not ask");
            }
            if (!waitFor(() -> action(view, name, "Restart") != null && action(view, name, "Delete") == null)) {
                throw new AssertionError(name + " does not offer the restart after " + actions[i]);
            }
        }
        snapshotRaw("plugins-restart.png");
        Files.write(changed.toPath(), names);
        restarting = true;
        click(view, names.get(0), "Restart");
        return true;
    }

    private static UpdateUnit unit(String codeName) {
        return UpdateManager.getDefault().getUpdateUnits(UpdateManager.TYPE.KIT_MODULE).stream()
                .filter(u -> codeName.equals(u.getCodeName())).findFirst().orElse(null);
    }

    /** Two installed plugins no other one needs. */
    private static List<String> twoPlugins() {
        List<String> names = new ArrayList<>();
        for (UpdateUnit u : UpdateManager.getDefault().getUpdateUnits(UpdateManager.TYPE.KIT_MODULE)) {
            OperationContainer<OperationSupport> delete = OperationContainer.createForUninstall();
            if (names.size() < 2 && u.getInstalled() != null && u.getInstalled().isEnabled() && !ViewSteps.SELF.equals(u.getCodeName())
                    && delete.canBeAdded(u, u.getInstalled()) && OperationContainer.createForDisable().canBeAdded(u, u.getInstalled())
                    && delete.add(u, u.getInstalled()).getRequiredElements().isEmpty()) {
                names.add(u.getCodeName());
            }
        }
        return names;
    }

    /** Where {@code text} is on the row of a plugin, null when it is not offered. On the EDT. */
    private static Point action(PluginsView view, String codeName, String text) {
        JList<PluginModel.Entry> list = list(view);
        for (int i = 0; list != null && i < list.getModel().getSize(); i++) {
            if (codeName.equals(list.getModel().getElementAt(i).codeName)) {
                list.ensureIndexIsVisible(i);
                Rectangle r = list.getCellBounds(i, i);
                for (int y = r.y + 2; y < r.y + r.height; y += 4) {
                    for (int x = r.x + r.width - 1; x > r.x; x -= 4) {
                        JLabel l = PluginCell.actionAt(list, new Point(x, y));
                        if (l != null && l.isEnabled() && text.equals(l.getText())) {
                            return new Point(x, y);
                        }
                    }
                }
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static JList<PluginModel.Entry> list(PluginsView view) {
        return find(view.installedPanel, JList.class);
    }

    private static void click(PluginsView view, String codeName, String text) throws Exception {
        onEdt(() -> {
            Point p = action(view, codeName, text);
            JList<PluginModel.Entry> list = list(view);
            for (int id : new int[] {MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED, MouseEvent.MOUSE_CLICKED}) {
                list.dispatchEvent(new MouseEvent(list, id, System.currentTimeMillis(), 0, p.x, p.y, 1, false, MouseEvent.BUTTON1));
            }
            return null;
        });
    }

    private static boolean confirm() {
        for (Window w : E2EDialogs.showing()) {
            AbstractButton ok = "Plugins".equals(((Dialog) w).getTitle()) ? E2EDialogs.link((Dialog) w, "OK") : null;
            if (ok != null) {
                ok.doClick();
                return true;
            }
        }
        return false;
    }
}
