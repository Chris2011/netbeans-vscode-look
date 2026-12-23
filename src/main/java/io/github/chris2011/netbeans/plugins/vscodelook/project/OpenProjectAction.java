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
    "TTL_AddProjects=Add Projects to the Group",
    "BTN_AddProjects=Add",
    "BTN_ThisWindow=This Window",
    "BTN_AddToThisWindow=Add to Workspace",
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

    /** Lets the user choose projects, open or not, without opening them; none: cancelled. Call on the EDT. */
    public static java.util.List<File> choose() {
        JFileChooser chooser = ProjectChooser.projectChooser();
        chooser.setDialogTitle(Bundle.TTL_AddProjects());
        chooser.setMultiSelectionEnabled(true);
        java.util.List<File> out = new java.util.ArrayList<>();
        if (chooser.showDialog(java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow(), Bundle.BTN_AddProjects())
                != JFileChooser.APPROVE_OPTION) {
            return out;
        }
        java.util.List<String> not = new java.util.ArrayList<>();
        for (File f : chooser.getSelectedFiles()) {
            File dir = FileUtil.normalizeFile(f);
            FileObject folder = FileUtil.toFileObject(dir);
            if (folder != null && folder.isFolder() && ProjectManager.getDefault().isProject(folder)) {
                out.add(dir);
            } else {
                not.add(dir.getPath());
            }
        }
        if (!not.isEmpty()) {
            DialogDisplayer.getDefault().notify(new NotifyDescriptor.Message(
                    Bundle.MSG_NotAProject(String.join(", ", not)), NotifyDescriptor.WARNING_MESSAGE));
        }
        return out;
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

    /**
     * Opens {@code project} in the window the user is in; asks "this window, add, or new window" when that window has
     * projects already.
     */
    public static void open(Project project, File dir) throws IOException {
        ProjectScope scope = ProjectScope.active();
        java.util.List<Project> here = java.util.Arrays.asList(scope.projects());
        if (here.contains(project)) {
            return;
        }
        if (here.isEmpty()) { // an empty window (or main window) takes it, as in VS Code
            into(scope, project, true);
            return;
        }
        Choice choice = rememberedChoice();
        if (choice == null) {
            Decision decision = asker.ask(true);
            if (decision == null || decision.choice == null) {
                return;
            }
            choice = decision.choice;
            if (decision.remember) {
                prefs().put(PREF_CHOICE, choice.name());
            }
        }
        if (choice == Choice.THIS_WINDOW) {
            into(scope, project, true);
        } else if (choice == Choice.ADD) {
            into(scope, project, false);
        } else {
            launcher.openInNewWindow(project);
        }
    }

    /** Opens {@code project} in the window of {@code scope} next to the projects there. Call on the EDT. */
    public static void add(ProjectScope scope, Project project) {
        into(scope, project, false);
    }

    /**
     * Opens {@code project} in the window of {@code scope} (out of any other window), with {@code replace} instead of
     * the projects there, which close (those of other windows stay); in the main window then as the main project.
     */
    static void into(ProjectScope scope, Project project, boolean replace) {
        java.util.List<Project> before = new java.util.ArrayList<>(java.util.Arrays.asList(scope.projects()));
        before.remove(project);
        ProjectWindows.moveInto(scope, project);
        if (replace) {
            OpenProjects.getDefault().close(before.toArray(new Project[0]));
            if (scope == ProjectScope.MAIN) {
                OpenProjects.getDefault().setMainProject(project);
            }
        }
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
