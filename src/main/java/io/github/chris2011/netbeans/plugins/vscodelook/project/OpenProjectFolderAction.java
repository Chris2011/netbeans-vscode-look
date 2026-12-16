package io.github.chris2011.netbeans.plugins.vscodelook.project;

import java.awt.event.ActionEvent;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.SwingUtilities;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ProjectManager;
import org.netbeans.api.project.ui.OpenProjects;
import org.openide.awt.DynamicMenuContent;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataFolder;
import org.openide.util.ContextAwareAction;
import org.openide.util.Lookup;
import org.openide.util.NbBundle.Messages;
import org.openide.util.RequestProcessor;

/** "Open Project" in the menu of a folder that is a project; replaces NetBeans' action, which opens it unasked. */
@Messages("CTL_OpenProjectFolder=Open Project")
public final class OpenProjectFolderAction extends AbstractAction implements ContextAwareAction {

    private static final RequestProcessor RP = new RequestProcessor(OpenProjectFolderAction.class);
    private final transient List<FileObject> folders = new ArrayList<>();

    public OpenProjectFolderAction() {
        this(Lookup.EMPTY);
    }

    private OpenProjectFolderAction(Lookup context) {
        super(Bundle.CTL_OpenProjectFolder());
        putValue(DynamicMenuContent.HIDE_WHEN_DISABLED, true);
        for (DataFolder d : context.lookupAll(DataFolder.class)) {
            if (ProjectManager.getDefault().isProject(d.getPrimaryFile())) {
                folders.add(d.getPrimaryFile());
            }
        }
        setEnabled(!folders.isEmpty());
    }

    @Override
    public Action createContextAwareInstance(Lookup context) {
        return new OpenProjectFolderAction(context);
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        RP.post(() -> { // loading a project may take a while
            List<Project> projects = new ArrayList<>();
            for (FileObject folder : folders) {
                try {
                    projects.add(ProjectManager.getDefault().findProject(folder));
                } catch (IOException ex) {
                    Logger.getLogger(OpenProjectFolderAction.class.getName()).log(Level.WARNING, "Could not open " + folder, ex);
                }
            }
            projects.removeIf(java.util.Objects::isNull);
            if (projects.size() > 1) { // several at once only fit next to each other
                OpenProjects.getDefault().open(projects.toArray(new Project[0]), false, true);
            } else if (projects.size() == 1) {
                SwingUtilities.invokeLater(() -> {
                    try {
                        OpenProjectAction.open(projects.get(0), FileUtil.toFile(projects.get(0).getProjectDirectory()));
                    } catch (IOException ex) {
                        Logger.getLogger(OpenProjectFolderAction.class.getName()).log(Level.WARNING, null, ex);
                    }
                });
            }
        });
    }
}
