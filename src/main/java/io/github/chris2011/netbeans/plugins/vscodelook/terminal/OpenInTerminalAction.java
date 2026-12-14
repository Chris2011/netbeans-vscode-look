package io.github.chris2011.netbeans.plugins.vscodelook.terminal;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import org.netbeans.api.project.Project;
import org.openide.awt.ActionID;
import org.openide.awt.ActionReference;
import org.openide.awt.ActionRegistration;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataFolder;
import org.openide.util.NbBundle.Messages;

/** "Open in Integrated Terminal" in the context menu of folders and projects (SPEC.md 2c). */
@Messages("CTL_OpenInTerminal=Open in Integrated Terminal")
public final class OpenInTerminalAction {

    private OpenInTerminalAction() {
    }

    @ActionID(category = "Window", id = "io.github.chris2011.netbeans.plugins.vscodelook.OpenFolderInTerminal")
    @ActionRegistration(displayName = "#CTL_OpenInTerminal")
    @ActionReference(path = "Loaders/folder/any/Actions", position = 1050)
    public static final class Folder implements ActionListener {
        private final DataFolder folder;

        public Folder(DataFolder folder) {
            this.folder = folder;
        }

        @Override
        public void actionPerformed(ActionEvent e) {
            File dir = FileUtil.toFile(folder.getPrimaryFile());
            if (dir != null) {
                TerminalPanel.openIn(dir);
            }
        }
    }

    @ActionID(category = "Window", id = "io.github.chris2011.netbeans.plugins.vscodelook.OpenProjectInTerminal")
    @ActionRegistration(displayName = "#CTL_OpenInTerminal")
    @ActionReference(path = "Projects/Actions", position = 1050)
    public static final class ForProject implements ActionListener {
        private final Project project;

        public ForProject(Project project) {
            this.project = project;
        }

        @Override
        public void actionPerformed(ActionEvent e) {
            File dir = FileUtil.toFile(project.getProjectDirectory());
            if (dir != null) {
                TerminalPanel.openIn(dir);
            }
        }
    }
}
