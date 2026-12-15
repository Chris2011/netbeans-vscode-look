package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.SectionLayout;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.Sections;

import java.awt.BorderLayout;
import java.awt.event.ActionEvent;
import java.awt.event.HierarchyEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ui.OpenProjects;
import org.openide.DialogDisplayer;
import org.openide.NotifyDescriptor;
import org.openide.filesystems.FileChangeAdapter;
import org.openide.filesystems.FileChangeListener;
import org.openide.filesystems.FileEvent;
import org.openide.filesystems.FileRenameEvent;
import org.openide.filesystems.FileUtil;
import org.openide.util.RequestProcessor;

/** The Source Control view: commit box, Staged Changes and Changes per repository (SPEC.md 2.5). */
public final class ScmView extends JPanel {

    static final RequestProcessor RP = new RequestProcessor(ScmView.class.getName(), 1);
    private volatile int changeCount;

    /** Contents of the sections "Repositories" and "Changes" (movable like every side bar section). */
    public final JPanel repositoriesPanel = new JPanel(new BorderLayout());
    public final JPanel changesPanel = new JPanel(new BorderLayout());
    private static final java.util.Map<ProjectScope, ScmView> INSTANCES = new java.util.concurrent.ConcurrentHashMap<>();
    private final ProjectScope scope;

    /** The Source Control controller of the main window's side bar (its panels may sit in any view). */
    public static ScmView instance() {
        return of(ProjectScope.MAIN);
    }

    /** The Source Control controller of one window: the repositories of its projects. */
    public static ScmView of(ProjectScope scope) {
        ScmView v = INSTANCES.get(scope);
        if (v == null) {
            v = new ScmView(scope);
            INSTANCES.put(scope, v);
        }
        return v;
    }

    /** A project window closed: its controller stops listening. */
    public static void dispose(ProjectScope scope) {
        ScmView v = INSTANCES.remove(scope);
        if (v != null) {
            v.debounce.stop();
            OpenProjects.getDefault().removePropertyChangeListener(v.onProjects);
            ProjectScope.removeChangeListener(v.onWindows);
            RP.post(() -> v.watched.forEach(root -> FileUtil.removeRecursiveListener(v.onChange, root)));
        }
    }

    private final java.beans.PropertyChangeListener onProjects = e -> later();
    private final javax.swing.event.ChangeListener onWindows = e -> later();
    private final Timer debounce = new Timer(800, e -> refresh());
    private final Set<File> watched = new LinkedHashSet<>();
    private final FileChangeListener onChange = new FileChangeAdapter() {
        @Override
        public void fileChanged(FileEvent fe) {
            later(fe);
        }

        @Override
        public void fileDataCreated(FileEvent fe) {
            later(fe);
        }

        @Override
        public void fileFolderCreated(FileEvent fe) {
            later(fe);
        }

        @Override
        public void fileDeleted(FileEvent fe) {
            later(fe);
        }

        @Override
        public void fileRenamed(FileRenameEvent fe) {
            later(fe);
        }
    };

    /** Number of changes over the main window's repositories, for the activity bar badge. */
    public static int changeCount() {
        return changeCount(ProjectScope.MAIN);
    }

    /** The same for one window; 0 until its Source Control was first shown. */
    public static int changeCount(ProjectScope scope) {
        ScmView v = INSTANCES.get(scope);
        return v == null ? 0 : v.changeCount;
    }

    private ScmView(ProjectScope scope) {
        super(new BorderLayout());
        this.scope = scope;
        debounce.setRepeats(false);
        for (JPanel p : new JPanel[] {repositoriesPanel, changesPanel}) {
            p.addHierarchyListener(e -> {
                if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && p.isShowing()) {
                    refresh();
                }
            });
        }
        OpenProjects.getDefault().addPropertyChangeListener(onProjects);
        ProjectScope.addChangeListener(onWindows);
        refresh();
    }

    private void later() {
        SwingUtilities.invokeLater(debounce::restart);
    }

    /** Changes inside .git are ignored: reading the status rewrites .git/index and would refresh forever. */
    private void later(FileEvent fe) {
        if (!fe.getFile().getPath().contains(".git/") && !fe.getFile().getNameExt().equals(".git")) {
            later();
        }
    }

    /** Reads all repositories in the background, then rebuilds the view. */
    void refresh() {
        RP.post(() -> {
            Set<File> roots = new LinkedHashSet<>();
            for (Project p : scope.projects()) {
                File dir = FileUtil.toFile(p.getProjectDirectory());
                File root = dir == null ? null : GitChanges.repositoryRoot(dir);
                if (root != null) {
                    roots.add(root);
                }
            }
            List<GitChanges.State> states = new ArrayList<>();
            int count = 0;
            for (File root : roots) {
                try {
                    GitChanges.State s = GitChanges.read(root);
                    states.add(s);
                    count += s.staged.size() + s.changes.size();
                } catch (Exception ex) {
                    // not readable (e.g. broken repository): leave it out of the view
                }
                if (watched.add(root)) {
                    FileUtil.addRecursiveListener(onChange, root);
                }
            }
            changeCount = count;
            ActivityBar.refresh();
            SwingUtilities.invokeLater(() -> show(states));
        });
    }

    static final String PREF_SELECTED = "scm.selectedRepository";
    /** Repositories shown last and the selected one, for tests. */
    volatile List<GitChanges.State> shownStates = List.of();

    /** The selected repository: the remembered one if still there, else the first. */
    static GitChanges.State selected(List<GitChanges.State> states) {
        String remembered = Settings.prefs().get(PREF_SELECTED, null);
        for (GitChanges.State s : states) {
            if (s.root.getPath().equals(remembered)) {
                return s;
            }
        }
        return states.isEmpty() ? null : states.get(0);
    }

    /** The repository whose changes are shown, or null. */
    GitChanges.State current() {
        return selected(shownStates);
    }

    /** Shows the last read state again (sort order or tree/list changed). Call on the EDT. */
    public void reshow() {
        show(shownStates);
    }

    /** The commit button of the shown repository (header action "Commit"). */
    void commitCurrent() {
        if (currentBox != null) {
            currentBox.commitButton.doClick();
        }
    }

    private CommitBox currentBox;

    void select(File root) {
        Settings.prefs().put(PREF_SELECTED, root.getPath());
        show(shownStates);
    }

    /** VS Code layout: the repositories on top (with more than one), the selected repository's changes below. */
    private void show(List<GitChanges.State> states) {
        shownStates = states;
        repositoriesPanel.removeAll();
        changesPanel.removeAll();
        if (states.isEmpty()) {
            JLabel none = new JLabel("<html>The open projects are not in a Git repository.");
            none.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
            changesPanel.add(none);
            SectionLayout.retitle(scope, "scm.repositories", "Repositories");
            SectionLayout.retitle(scope, "scm.changes", "Changes");
        } else {
            GitChanges.State current = selected(states);
            repositoriesPanel.add(RepositoryList.create(this, ScmHeaderActions.sorted(states), current));
            changesPanel.add(repository(current));
            SectionLayout.retitle(scope, "scm.repositories", "Repositories  " + states.size());
            SectionLayout.retitle(scope, "scm.changes", current.root.getName() + "  \u2387 " + current.branch);
        }
        for (JPanel p : new JPanel[] {repositoriesPanel, changesPanel}) {
            p.revalidate();
            p.repaint();
        }
    }

    private JPanel repository(GitChanges.State state) {
        RepositoryPanel panel = new RepositoryPanel();
        CommitBox box = panel.commitBox;
        currentBox = box;
        JTextArea message = box.message;
        message.putClientProperty("JTextField.placeholderText",
                "Message (Ctrl+Enter to commit on '" + state.branch + "')");
        // FlatLaf style with theme references: stays right after a light/dark switch
        box.commitButton.putClientProperty("FlatLaf.style",
                "background: $Button.default.background; foreground: $Button.default.foreground");
        AbstractAction doCommit = new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                commit(state, message);
            }
        };
        box.commitButton.addActionListener(doCommit);
        message.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.CTRL_DOWN_MASK), "commit");
        message.getActionMap().put("commit", doCommit);
        box.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));

        // staged and unstaged changes: one tree below the commit box (part of the commit area, no sections)
        panel.listsHolder.add(ChangeTree.create(this, state));
        return panel;
    }

    /** VS Code's git decoration color for a status letter, from the theme. */
    static String color(char letter) {
        switch (letter) {
            case 'M': return Colors.hex("VSCodeLook.git.modified", "#E2C08D", "#667309");
            case 'A': case 'U': return Colors.hex("VSCodeLook.git.added", "#73C991", "#587C0C");
            case 'D': return Colors.hex("VSCodeLook.git.deleted", "#C74E39", "#AD0707");
            default: return Colors.hex("VSCodeLook.git.conflict", "#E4676B", "#AD0707");
        }
    }

    static JMenuItem item(String text, Runnable r) {
        JMenuItem item = new JMenuItem(text);
        item.addActionListener(e -> r.run());
        return item;
    }

    interface GitOp {
        void run() throws Exception;
    }

    void run(GitOp op) {
        RP.post(() -> {
            try {
                op.run();
            } catch (Exception ex) {
                DialogDisplayer.getDefault().notifyLater(new NotifyDescriptor.Message(
                        "Git: " + ex.getMessage(), NotifyDescriptor.ERROR_MESSAGE));
            }
            refresh();
        });
    }

    private void commit(GitChanges.State state, JTextArea message) {
        String text = message.getText().trim();
        if (text.isEmpty()) {
            DialogDisplayer.getDefault().notify(new NotifyDescriptor.Message("Enter a commit message."));
            return;
        }
        boolean all = false;
        if (state.staged.isEmpty()) {
            if (state.changes.isEmpty()) {
                return;
            }
            NotifyDescriptor.Confirmation ask = new NotifyDescriptor.Confirmation(
                    "There are no staged changes. Stage all your changes and commit them directly?",
                    "Commit", NotifyDescriptor.YES_NO_OPTION);
            if (DialogDisplayer.getDefault().notify(ask) != NotifyDescriptor.YES_OPTION) {
                return;
            }
            all = true;
        }
        boolean stageAll = all;
        message.setText("");
        run(() -> GitChanges.commit(state, text, stageAll));
    }

    void discard(File root, GitChanges.Entry entry) {
        String what = entry.letter == 'U' ? "delete the untracked file " : "discard the changes in ";
        NotifyDescriptor.Confirmation ask = new NotifyDescriptor.Confirmation(
                "Do you want to " + what + entry.path + "? This cannot be undone.",
                "Discard Changes", NotifyDescriptor.OK_CANCEL_OPTION, NotifyDescriptor.WARNING_MESSAGE);
        if (DialogDisplayer.getDefault().notify(ask) == NotifyDescriptor.OK_OPTION) {
            run(() -> GitChanges.discard(root, entry));
        }
    }

}
