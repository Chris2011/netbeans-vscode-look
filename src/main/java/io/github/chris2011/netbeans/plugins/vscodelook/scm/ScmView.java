package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.common.GeneratedFolders;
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
            v.read.cancel();
            OpenProjects.getDefault().removePropertyChangeListener(v.onProjects);
            ProjectScope.removeChangeListener(v.onWindows);
            RP.post(() -> v.watched.forEach(root -> FileUtil.removeRecursiveListener(v.onChange, root)));
        }
    }

    private final java.beans.PropertyChangeListener onProjects = e -> later();
    private final javax.swing.event.ChangeListener onWindows = e -> later();
    /** Waits for a pause in the changes; each further one postpones it. */
    private static final int PAUSE_MS = 800;
    private final RequestProcessor.Task read = RP.create(this::read);
    /** Repositories with changed files; the others are not read again. */
    private final Set<File> changed = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private volatile boolean readAll;
    /** The last state of each repository. Only used in {@link #RP}. */
    private final java.util.Map<File, GitChanges.State> known = new java.util.HashMap<>();
    private volatile long lastRead;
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
        for (JPanel p : new JPanel[] {repositoriesPanel, changesPanel}) {
            p.addHierarchyListener(e -> {
                if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && p.isShowing()
                        && System.nanoTime() - lastRead > 10_000_000_000L) { // commits made elsewhere are not listened to
                    refresh();
                }
            });
        }
        OpenProjects.getDefault().addPropertyChangeListener(onProjects);
        ProjectScope.addChangeListener(onWindows);
        refresh();
    }

    private void later() {
        readAll = true;
        read.schedule(PAUSE_MS);
    }

    /** Changes inside .git are ignored: reading the status rewrites .git/index and would refresh forever. */
    private void later(FileEvent fe) {
        File f = FileUtil.toFile(fe.getFile());
        File root = f == null || f.getName().equals(".git") || fe.getFile().getPath().contains("/.git/") ? null
                : GitChanges.repositoryRoot(f.isDirectory() ? f : f.getParentFile());
        if (root != null) {
            changed.add(root);
            read.schedule(PAUSE_MS);
        }
    }

    /** Reads all repositories in the background. */
    void refresh() {
        readAll = true;
        read.schedule(0);
    }

    /** Reads the repositories that changed (or all) and shows them if something is different. Only in {@link #RP}. */
    private void read() {
        boolean all = readAll;
        readAll = false;
        Set<File> again = new java.util.HashSet<>(changed);
        changed.removeAll(again);
        Set<File> roots = new LinkedHashSet<>();
        for (Project p : scope.projects()) {
            File dir = FileUtil.toFile(p.getProjectDirectory());
            File root = dir == null ? null : GitChanges.repositoryRoot(dir);
            if (root != null) {
                roots.add(root);
            }
        }
        known.keySet().retainAll(roots);
        List<GitChanges.State> states = new ArrayList<>();
        int count = 0;
        for (File root : roots) {
            if (all || again.contains(root) || !known.containsKey(root)) {
                try {
                    known.put(root, GitChanges.read(root));
                } catch (Exception ex) {
                    // locked by another Git for a moment: the last state stays; never readable: not in the view
                }
            }
            GitChanges.State s = known.get(root);
            if (s != null) {
                states.add(s);
                count += s.staged.size() + s.changes.size();
            }
            if (watched.add(root)) {
                FileUtil.addRecursiveListener(onChange, root, f -> !GeneratedFolders.is(f.getName()), null);
            }
        }
        lastRead = System.nanoTime();
        if (count != changeCount) {
            changeCount = count;
            ActivityBar.refresh();
        }
        SwingUtilities.invokeLater(() -> {
            if (!shownOnce || !same(states, shownStates)) {
                show(states);
            }
        });
    }

    private static boolean same(List<GitChanges.State> a, List<GitChanges.State> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            if (!a.get(i).sameAs(b.get(i))) {
                return false;
            }
        }
        return true;
    }

    private boolean shownOnce;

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
        if (shownPanel != null) {
            shownPanel.commitBox.commitButton.doClick();
        }
    }

    /** The shown repository: kept while it stays the same one, with the message being written. */
    private RepositoryPanel shownPanel;
    private GitChanges.State shown;
    /** Messages begun in other repositories. */
    private final java.util.Map<File, String> drafts = new java.util.HashMap<>();

    void select(File root) {
        Settings.prefs().put(PREF_SELECTED, root.getPath());
        show(shownStates);
    }

    /** VS Code layout: the repositories on top (with more than one), the selected repository's changes below. */
    private void show(List<GitChanges.State> states) {
        shownStates = states;
        shownOnce = true;
        repositoriesPanel.removeAll();
        if (states.isEmpty()) {
            keepDraft();
            shownPanel = null;
            changesPanel.removeAll();
            JLabel none = new JLabel("<html>The open projects are not in a Git repository.");
            none.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
            changesPanel.add(none);
            SectionLayout.retitle(scope, "scm.repositories", "Repositories");
            SectionLayout.retitle(scope, "scm.changes", "Changes");
        } else {
            GitChanges.State current = selected(states);
            repositoriesPanel.add(RepositoryList.create(this, ScmHeaderActions.sorted(states), current));
            JPanel panel = repository(current);
            if (panel.getParent() != changesPanel) {
                changesPanel.removeAll();
                changesPanel.add(panel);
            }
            SectionLayout.retitle(scope, "scm.repositories", "Repositories  " + states.size());
            SectionLayout.retitle(scope, "scm.changes", current.root.getName() + "  \u2387 " + current.branch);
        }
        for (JPanel p : new JPanel[] {repositoriesPanel, changesPanel}) {
            p.revalidate();
            p.repaint();
        }
    }

    private void keepDraft() {
        if (shownPanel != null) {
            drafts.put(shown.root, shownPanel.commitBox.message.getText());
        }
    }

    private JPanel repository(GitChanges.State state) {
        if (shownPanel == null || !shown.root.equals(state.root)) {
            keepDraft();
            shownPanel = newPanel();
            shownPanel.commitBox.message.setText(drafts.getOrDefault(state.root, ""));
        }
        shown = state;
        shownPanel.commitBox.message.putClientProperty("JTextField.placeholderText",
                "Message (Ctrl+Enter to commit on '" + state.branch + "')");
        // staged and unstaged changes: one tree below the commit box (part of the commit area, no sections)
        JPanel holder = shownPanel.listsHolder;
        javax.swing.JScrollPane tree = ChangeTree.create(this, state);
        if (holder.getComponentCount() > 0) { // scrolled as before
            java.awt.Point at = ((javax.swing.JScrollPane) holder.getComponent(0)).getViewport().getViewPosition();
            SwingUtilities.invokeLater(() -> tree.getViewport().setViewPosition(at));
            holder.removeAll();
        }
        holder.add(tree);
        return shownPanel;
    }

    private RepositoryPanel newPanel() {
        RepositoryPanel panel = new RepositoryPanel();
        CommitBox box = panel.commitBox;
        JTextArea message = box.message;
        // FlatLaf style with theme references: stays right after a light/dark switch
        box.commitButton.putClientProperty("FlatLaf.style",
                "background: $Button.default.background; foreground: $Button.default.foreground");
        AbstractAction doCommit = new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                commit(shown, message);
            }
        };
        box.commitButton.addActionListener(doCommit);
        message.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.CTRL_DOWN_MASK), "commit");
        message.getActionMap().put("commit", doCommit);
        box.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        return panel;
    }

    /** VS Code's git decoration color for a status letter, from the theme. */
    static java.awt.Color color(char letter) {
        switch (letter) {
            case 'M': return Colors.color("VSCodeLook.git.modified", "#E2C08D", "#667309");
            case 'A': case 'U': return Colors.color("VSCodeLook.git.added", "#73C991", "#587C0C");
            case 'D': return Colors.color("VSCodeLook.git.deleted", "#C74E39", "#AD0707");
            default: return Colors.color("VSCodeLook.git.conflict", "#E4676B", "#AD0707");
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
