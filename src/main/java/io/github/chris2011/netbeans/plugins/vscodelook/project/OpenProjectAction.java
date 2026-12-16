package io.github.chris2011.netbeans.plugins.vscodelook.project;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.prefs.Preferences;
import javax.swing.JCheckBox;
import javax.swing.JFileChooser;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ProjectManager;
import org.netbeans.api.project.ui.OpenProjects;
import org.netbeans.spi.project.ui.support.ProjectChooser;
import org.openide.DialogDisplayer;
import org.openide.NotifyDescriptor;
import org.openide.awt.ActionID;
import org.openide.awt.ActionReference;
import org.openide.awt.ActionRegistration;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.util.NbBundle.Messages;
import org.openide.windows.WindowManager;

/**
 * Replaces File &gt; Open Project (menu, toolbar, Ctrl+Shift+O and Projects window via layer.xml):
 * when projects are already open it asks, like IntelliJ, whether to open in this window or in a new one
 * (see SPEC.md, section 3).
 */
@ActionID(category = "Project", id = "io.github.chris2011.netbeans.plugins.vscodelook.OpenProjectAction")
@ActionRegistration(displayName = "#CTL_OpenProject", iconBase = "io/github/chris2011/netbeans/plugins/vscodelook/icons/openProject.svg")
@Messages({
    "CTL_OpenProject=&Open Project...",
    "TTL_OpenProject=Open Project",
    "BTN_ThisWindow=This Window",
    "BTN_AddToThisWindow=Add to This Window",
    "BTN_NewWindow=New Window",
    "# {0} - folder",
    "MSG_NotAProject=Not a NetBeans project: {0}"
})
public final class OpenProjectAction implements ActionListener {

    public enum Choice { THIS_WINDOW, ADD, NEW_WINDOW }

    /** The user's answer; {@code null} choice means cancel. */
    public static final class Decision {
        final Choice choice;
        final boolean remember;

        Decision(Choice choice, boolean remember) {
            this.choice = choice;
            this.remember = remember;
        }
    }

    public interface Asker {
        /** {@code canAdd}: this window can hold several projects. */
        Decision ask(boolean canAdd);
    }

    public interface Launcher {
        void openInNewWindow(Project project) throws IOException;
    }

    public static final String PREF_CHOICE = "openProjectChoice";
    private static final Logger LOG = Logger.getLogger(OpenProjectAction.class.getName());

    /** Replaced by tests. */
    static Asker asker = OpenProjectAction::askUser;
    static Launcher launcher = ProjectWindows::open; // same instance, own window

    /** This action as registered (name, icon), in the place of NetBeans' own (layer.xml). */
    public static javax.swing.Action action() {
        return FileUtil.getConfigObject(
                "Actions/Project/io-github-chris2011-netbeans-plugins-vscodelook-OpenProjectAction.instance", javax.swing.Action.class);
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        JFileChooser chooser = ProjectChooser.projectChooser();
        if (chooser.showOpenDialog(parent()) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File dir = FileUtil.normalizeFile(chooser.getSelectedFile());
        try {
            Project project = findProject(dir);
            if (project == null) {
                DialogDisplayer.getDefault().notify(new NotifyDescriptor.Message(
                        Bundle.MSG_NotAProject(dir), NotifyDescriptor.WARNING_MESSAGE));
                return;
            }
            open(project, dir);
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "Could not open project " + dir, ex);
        }
    }

    /** The window the user is in. */
    private static java.awt.Window parent() {
        java.awt.Window project = ProjectWindows.windowOf(
                java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow());
        return project != null ? project : WindowManager.getDefault().getMainWindow();
    }

    public static Project findProject(File dir) throws IOException {
        FileObject folder = FileUtil.toFileObject(dir);
        return folder == null ? null : ProjectManager.getDefault().findProject(folder);
    }

    /** Opens {@code project}, asking "this window or new window" when other projects are open. */
    public static void open(Project project, File dir) throws IOException {
        if (ProjectScope.active().projects().length == 0) {
            replaceOpenProjects(project);
            return;
        }
        boolean canAdd = ProjectScope.active() == ProjectScope.MAIN; // a project window is bound to its project
        Choice choice = rememberedChoice();
        if (choice == null || choice == Choice.ADD && !canAdd) {
            Decision decision = asker.ask(canAdd);
            if (decision == null || decision.choice == null) {
                return;
            }
            choice = decision.choice;
            if (decision.remember) {
                prefs().put(PREF_CHOICE, choice.name());
            }
        }
        if (choice == Choice.THIS_WINDOW) {
            replaceOpenProjects(project);
        } else if (choice == Choice.ADD) {
            add(project);
        } else {
            launcher.openInNewWindow(project);
        }
    }

    /** Opens {@code project} in the main window next to the projects there. Call on the EDT. */
    public static void add(Project project) {
        ProjectWindows.release(FileUtil.toFile(project.getProjectDirectory()));
        OpenProjects.getDefault().open(new Project[] {project}, false, true);
    }

    /**
     * Closes the projects of this window (those of other windows stay), then opens {@code project} in it; in the main
     * window as the main project.
     */
    static void replaceOpenProjects(Project project) {
        OpenProjects projects = OpenProjects.getDefault();
        ProjectScope scope = ProjectScope.active();
        if (scope != ProjectScope.MAIN) { // a project window is bound to its project: a new one takes its place
            if (java.util.Arrays.asList(scope.projects()).contains(project)) {
                return;
            }
            java.awt.Rectangle place = parent().getBounds();
            ProjectWindows.open(project);
            java.awt.Window opened = ProjectWindows.windowOfProject(FileUtil.toFile(project.getProjectDirectory()));
            if (opened != null) {
                opened.setBounds(place);
            }
            projects.close(scope.projects());
            return;
        }
        ProjectWindows.release(FileUtil.toFile(project.getProjectDirectory()));
        projects.close(scope.projects());
        projects.open(new Project[] {project}, false, true);
        projects.setMainProject(project);
    }

    public static Choice rememberedChoice() {
        String value = prefs().get(PREF_CHOICE, null);
        try {
            return value == null ? null : Choice.valueOf(value);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public static Preferences prefs() {
        return io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings.prefs();
    }

    private static Decision askUser(boolean canAdd) {
        OpenProjectChoicePanel panel = new OpenProjectChoicePanel();
        JCheckBox remember = panel.remember;
        String thisWindow = Bundle.BTN_ThisWindow();
        String add = Bundle.BTN_AddToThisWindow();
        String newWindow = Bundle.BTN_NewWindow();
        NotifyDescriptor d = new NotifyDescriptor(panel, Bundle.TTL_OpenProject(), NotifyDescriptor.DEFAULT_OPTION,
                NotifyDescriptor.QUESTION_MESSAGE,
                canAdd ? new Object[] {thisWindow, add, newWindow, NotifyDescriptor.CANCEL_OPTION}
                        : new Object[] {thisWindow, newWindow, NotifyDescriptor.CANCEL_OPTION}, thisWindow);
        Object result = DialogDisplayer.getDefault().notify(d);
        return decision(result, thisWindow, add, newWindow, remember.isSelected());
    }

    /** The pressed button as a choice (null: cancelled or closed). */
    static Decision decision(Object pressed, String thisWindow, String add, String newWindow, boolean remember) {
        Choice choice = thisWindow.equals(pressed) ? Choice.THIS_WINDOW : add.equals(pressed) ? Choice.ADD
                : newWindow.equals(pressed) ? Choice.NEW_WINDOW : null;
        return new Decision(choice, remember);
    }
}
