package io.github.chris2011.netbeans.plugins.vscodelook.project;

import java.awt.event.ActionEvent;
import java.io.File;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.AbstractAction;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;
import org.netbeans.api.project.Project;
import org.netbeans.modules.project.ui.api.RecentProjects;
import org.netbeans.modules.project.ui.api.UnloadedProjectInformation;
import org.openide.DialogDisplayer;
import org.openide.NotifyDescriptor;
import org.openide.awt.ActionID;
import org.openide.awt.ActionRegistration;
import org.openide.util.NbBundle.Messages;
import org.openide.util.Utilities;
import org.openide.util.actions.Presenter;

/**
 * File › Open Recent Project with the same question as Open Project: this window or a new window (SPEC.md 3).
 * Replaces NetBeans' entry through the layer (same file names, the original is hidden); the list comes from the
 * public {@link RecentProjects} API.
 */
@ActionID(category = "Project", id = "io.github.chris2011.netbeans.plugins.vscodelook.OpenRecentProjectAction")
@ActionRegistration(displayName = "#CTL_OpenRecentProject", lazy = false)
@Messages({
    "CTL_OpenRecentProject=Open Recent &Project",
    "LBL_NoRecentProjects=No Recent Projects",
    "# {0} - folder",
    "MSG_RecentGone=The project is not there anymore: {0}"
})
public final class OpenRecentProjectAction extends AbstractAction implements Presenter.Menu, Presenter.Popup {

    private static final Logger LOG = Logger.getLogger(OpenRecentProjectAction.class.getName());

    public OpenRecentProjectAction() {
        super(Bundle.CTL_OpenRecentProject());
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        // only the submenu does something
    }

    @Override
    public JMenuItem getMenuPresenter() {
        JMenu menu = new JMenu(this);
        org.openide.awt.Mnemonics.setLocalizedText(menu, Bundle.CTL_OpenRecentProject());
        menu.addMenuListener(new MenuListener() {
            @Override
            public void menuSelected(MenuEvent e) {
                fill(menu, RecentProjects.getDefault().getRecentProjectInformation());
            }

            @Override
            public void menuDeselected(MenuEvent e) {
            }

            @Override
            public void menuCanceled(MenuEvent e) {
            }
        });
        return menu;
    }

    @Override
    public JMenuItem getPopupPresenter() {
        return getMenuPresenter();
    }

    /** One item per recent project; a click opens it like Open Project (asking this/new window). */
    static void fill(JMenu menu, List<UnloadedProjectInformation> recent) {
        menu.removeAll();
        if (recent.isEmpty()) {
            JMenuItem none = new JMenuItem(Bundle.LBL_NoRecentProjects());
            none.setEnabled(false);
            menu.add(none);
            return;
        }
        for (UnloadedProjectInformation info : recent) {
            JMenuItem item = new JMenuItem(info.getDisplayName(), info.getIcon());
            item.addActionListener(e -> open(info));
            menu.add(item);
        }
    }

    static void open(UnloadedProjectInformation info) {
        try {
            File dir = Utilities.toFile(info.getURL().toURI());
            Project project = OpenProjectAction.findProject(dir);
            if (project == null) {
                DialogDisplayer.getDefault().notify(new NotifyDescriptor.Message(
                        Bundle.MSG_RecentGone(dir), NotifyDescriptor.WARNING_MESSAGE));
                return;
            }
            OpenProjectAction.open(project, dir);
        } catch (Exception ex) {
            LOG.log(Level.WARNING, "Could not open recent project " + info.getURL(), ex);
        }
    }
}
