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
    /** Content of the section "Graph". */
    public final GraphView graph = new GraphView(this);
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
            v.dispose();
        }
    }

    void dispose() {
        disposed = true;
        read.cancel();
        OpenProjects.getDefault().removePropertyChangeListener(onProjects);
        ProjectScope.removeChangeListener(onWindows);
        Settings.prefs().removePreferenceChangeListener(onOption);
        FileUtil.removeFileChangeListener(onChange);
        watch.close();
        graph.dispose();
    }

    private final java.beans.PropertyChangeListener onProjects = e -> later();
    private final javax.swing.event.ChangeListener onWindows = e -> later();
    /** Order of the repositories, tree or list: also changed in the options. */
    private final java.util.prefs.PreferenceChangeListener onOption = e -> {
        if (ScmHeaderActions.SORT.equals(e.getKey()) || ChangeTree.TREE_PREF.equals(e.getKey())) {
            javax.swing.SwingUtilities.invokeLater(this::reshow);
        }
    };
    /** Waits for a pause in the changes; each further one postpones it. */
    private static final int PAUSE_MS = 800;
    /** Finds the repositories and has those read that need it; never reads one itself, so it is always quick. */
    private final RequestProcessor.Task read = RP.create(this::read);
    /** Several repositories at once: a large one (a minute for a NetBeans checkout) does not hold up the others. */
    private static final RequestProcessor READERS = new RequestProcessor(ScmView.class.getName() + " status", 4);
    /** Repositories with changed files; the others are not read again. */
    private final Set<File> changed = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** Repositories waiting for a reader or being read. */
    private final Set<File> reading = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private volatile boolean readAll;
    /** The last state of each repository. */
    private final java.util.Map<File, GitChanges.State> known = new java.util.concurrent.ConcurrentHashMap<>();
    /** The repositories of this window's projects, in their order. */
    private volatile List<File> roots = List.of();
    /** Not before this time again: a repository that takes long to read is not read all the time. */
    private final java.util.Map<File, Long> notBefore = new java.util.concurrent.ConcurrentHashMap<>();
    private volatile long lastRead;
    private volatile boolean disposed;
    private final RepositoryWatch watch = new RepositoryWatch(this::changed);
    /** Files changed by NetBeans itself, where there is no watch. */
    private final FileChangeListener onChange = new FileChangeAdapter() {
        @Override
        public void fileChanged(FileEvent fe) {
            changed(fe);
        }

        @Override
        public void fileDataCreated(FileEvent fe) {
            changed(fe);
        }

        @Override
        public void fileFolderCreated(FileEvent fe) {
            if (isRepository(fe)) {
                changed(fe);
            }
        }

        @Override
        public void fileDeleted(FileEvent fe) {
            changed(fe);
        }

        @Override
        public void fileRenamed(FileRenameEvent fe) {
            changed(fe);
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
        this(scope, () -> repositories(scope), GitChanges::read);
    }

    ScmView(ProjectScope scope, java.util.function.Supplier<Set<File>> repositories, Reader reader) {
        super(new BorderLayout());
        this.scope = scope;
        this.repositories = repositories;
        this.reader = reader;
        for (JPanel p : new JPanel[] {repositoriesPanel, changesPanel}) {
            p.addHierarchyListener(e -> {
                if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && p.isShowing()) {
                    GitChanges.State current = current();
                    if (current == null) { // "git init" in a terminal
                        read.schedule(0);
                    } else if (System.nanoTime() - lastRead > 10_000_000_000L) { // staged elsewhere: that is not listened to
                        changed(current.root);
                    }
                }
            });
        }
        OpenProjects.getDefault().addPropertyChangeListener(onProjects);
        ProjectScope.addChangeListener(onWindows);
        Settings.prefs().addPreferenceChangeListener(onOption);
        FileUtil.addFileChangeListener(onChange);
        refresh();
    }

    private void later() {
        readAll = true;
        read.schedule(PAUSE_MS);
    }

    private void changed(File root) {
        changed.add(root);
        read.schedule(PAUSE_MS);
    }

    private static boolean isRepository(FileEvent fe) {
        return fe.getFile().getNameExt().equals(".git");
    }

    /** On whatever thread changes the file: only paths are compared. */
    private void changed(FileEvent fe) {
        if (isRepository(fe)) { // a repository comes or goes
            read.schedule(PAUSE_MS);
            return;
        }
        File f = FileUtil.toFile(fe.getFile());
        File root = null;
        for (File each : f == null ? List.<File>of() : roots) { // the innermost: repositories lie in others
            if (f.toPath().startsWith(each.toPath()) && (root == null || each.getPath().length() > root.getPath().length())) {
                root = each;
            }
        }
        if (root != null && RepositoryWatch.matters(root.toPath().relativize(f.toPath()))) {
            changed(root);
        }
    }

    /** Reads all repositories in the background. */
    void refresh() {
        readAll = true;
        notBefore.clear();
        read.schedule(0);
    }

    /** The repositories of a window's projects. */
    private static Set<File> repositories(ProjectScope scope) {
        Set<File> out = new LinkedHashSet<>();
        for (Project p : scope.projects()) {
            File dir = FileUtil.toFile(p.getProjectDirectory());
            File root = dir == null ? null : GitChanges.repositoryRoot(dir);
            if (root != null) {
                out.add(root);
            }
        }
        return out;
    }

    /** Reads one repository (tests replace it). */
    interface Reader {
        GitChanges.State read(File root) throws Exception;
    }

    private final java.util.function.Supplier<Set<File>> repositories;
    private final Reader reader;

    /** Lists the repositories at once and has the changed (or all) read. Only in {@link #RP}. */
    private void read() {
        if (disposed) {
            return;
        }
        boolean all = readAll;
        readAll = false;
        Set<File> again = new java.util.HashSet<>(changed);
        changed.removeAll(again);
        Set<File> now = repositories.get();
        known.keySet().retainAll(now);
        List<File> toRead = new ArrayList<>();
        for (File root : now) {
            GitChanges.State s = known.computeIfAbsent(root,
                    r -> new GitChanges.State(r, GitChanges.branchOf(r), "Reading the changes\u2026"));
            if (all || again.contains(root) || s.note != null) {
                toRead.add(root);
            }
        }
        roots = List.copyOf(now);
        lastRead = System.nanoTime();
        publish();
        GitChanges.State current = selected(states());
        if (current != null && toRead.remove(current.root)) { // the one looked at comes first
            toRead.add(0, current.root);
        }
        toRead.forEach(this::readLater);
        watch.watch(now);
    }

    private void readLater(File root) {
        if (!reading.add(root)) {
            changed.add(root); // once more when it is done
            return;
        }
        long wait = notBefore.getOrDefault(root, 0L) - System.currentTimeMillis();
        READERS.post(() -> {
            long start = System.currentTimeMillis();
            GitChanges.State state;
            try {
                state = reader.read(root);
            } catch (Exception | LinkageError ex) {
                GitChanges.State last = known.get(root);
                // locked by another Git for a moment: the last state stays
                state = last != null && last.note == null ? last : new GitChanges.State(root, GitChanges.branchOf(root),
                        "This repository cannot be read: " + ex.getMessage());
                LOG.log(java.util.logging.Level.INFO, "Git status of " + root, ex);
            }
            long end = System.currentTimeMillis();
            notBefore.put(root, end + 2 * (end - start));
            known.replace(root, state); // not when its projects were closed meanwhile
            reading.remove(root);
            if (!disposed) {
                publish();
                GitChanges.State now = state;
                SwingUtilities.invokeLater(() -> graph.update(now));
                if (changed.contains(root)) {
                    read.schedule(PAUSE_MS);
                }
            }
        }, (int) Math.max(0, Math.min(wait, 60_000)));
    }

    private static final java.util.logging.Logger LOG = java.util.logging.Logger.getLogger(ScmView.class.getName());

    private List<GitChanges.State> states() {
        List<GitChanges.State> states = new ArrayList<>();
        for (File root : roots) {
            GitChanges.State s = known.get(root);
            if (s != null) {
                states.add(s);
            }
        }
        return states;
    }

    /** Shows what is known now, if something is different. */
    private void publish() {
        int count = states().stream().mapToInt(s -> s.staged.size() + s.changes.size()).sum();
        if (count != changeCount) {
            changeCount = count;
            ActivityBar.refresh();
        }
        SwingUtilities.invokeLater(() -> {
            List<GitChanges.State> states = states();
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
            graph.show(null);
        } else {
            GitChanges.State current = selected(states);
            repositoriesPanel.add(RepositoryList.create(this, ScmHeaderActions.sorted(states), current));
            JPanel panel = repository(current);
            if (panel.getParent() != changesPanel) {
                changesPanel.removeAll();
                changesPanel.add(panel);
            }
            graph.show(current);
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
        shownPanel.commitBox.commitButton.setEnabled(state.note == null);
        java.awt.Component before = holder.getComponentCount() > 0 ? holder.getComponent(0) : null;
        holder.removeAll();
        if (state.note != null) {
            JLabel note = new JLabel("<html>" + state.note.replace("&", "&amp;").replace("<", "&lt;"));
            note.setVerticalAlignment(JLabel.TOP);
            note.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
            holder.add(note);
            return shownPanel;
        }
        javax.swing.JScrollPane tree = ChangeTree.create(this, state);
        if (before instanceof javax.swing.JScrollPane) { // scrolled as before
            java.awt.Point at = ((javax.swing.JScrollPane) before).getViewport().getViewPosition();
            SwingUtilities.invokeLater(() -> tree.getViewport().setViewPosition(at));
        }
        holder.add(tree);
        return shownPanel;
    }

    private RepositoryPanel newPanel() {
        RepositoryPanel panel = new RepositoryPanel();
        CommitBox box = panel.commitBox;
        JTextArea message = box.message;
        box.commitButton.putClientProperty("FlatLaf.style", Colors.ACCENT_BUTTON);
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

    /** Does something in a repository in the background and reads it again. */
    void run(File root, GitOp op) {
        RP.post(() -> {
            try {
                op.run();
            } catch (Exception ex) {
                DialogDisplayer.getDefault().notifyLater(new NotifyDescriptor.Message(
                        "Git: " + ex.getMessage(), NotifyDescriptor.ERROR_MESSAGE));
            }
            notBefore.remove(root); // the user waits for this one
            changed.add(root);
            read.schedule(0);
        });
    }

    /** Reads one repository now. */
    void refresh(File root) {
        notBefore.remove(root);
        changed.add(root);
        read.schedule(0);
    }

    /** VS Code's Synchronize Changes: pull, then push; a branch that is only here is published. Asks first. */
    void synchronize(GitChanges.State s) {
        if (s.upstream == null) {
            publish(s, "origin", () -> { });
        } else {
            remote(s, "Synchronizing ", "Synchronize Changes", "Pull and push commits of " + s.root.getName() + " from and to '" + s.upstream + "'?",
                    () -> { }, new String[] {"pull"}, new String[] {"push"});
        }
    }

    /** Pushes a branch that is only here, then {@code after} on the EDT. Asks first. */
    void publish(GitChanges.State s, String remote, Runnable after) {
        remote(s, "Publishing ", "Publish Branch", "The branch '" + s.branch + "' of " + s.root.getName() + " has no remote branch. Publish it to '"
                + remote + "'?", after, new String[] {"push", "-u", remote, s.branch});
    }

    private void remote(GitChanges.State s, String doing, String title, String question, Runnable after, String[]... commands) {
        if (!GitStatusCommand.available()) {
            DialogDisplayer.getDefault().notify(new NotifyDescriptor.Message("This needs an installed Git."));
            return;
        }
        NotifyDescriptor.Confirmation ask = new NotifyDescriptor.Confirmation(question, title, NotifyDescriptor.OK_CANCEL_OPTION);
        if (DialogDisplayer.getDefault().notify(ask) != NotifyDescriptor.OK_OPTION) {
            return;
        }
        READERS.post(() -> {
            org.netbeans.api.progress.ProgressHandle progress = org.netbeans.api.progress.ProgressHandle.createHandle(
                    doing + s.root.getName());
            progress.start();
            try {
                for (String[] c : commands) {
                    GitStatusCommand.run(s.root, c);
                }
                SwingUtilities.invokeLater(after);
            } catch (java.io.IOException ex) {
                DialogDisplayer.getDefault().notifyLater(new NotifyDescriptor.Message(ex.getMessage(), NotifyDescriptor.ERROR_MESSAGE));
            } finally {
                progress.finish();
                refresh(s.root);
            }
        });
    }

    private void commit(GitChanges.State state, JTextArea message) {
        if (state.note != null) {
            return; // its changes are not known yet
        }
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
        run(state.root, () -> GitChanges.commit(state, text, stageAll));
    }

    void discard(File root, GitChanges.Entry entry) {
        String what = entry.letter == 'U' ? "delete the untracked file " : "discard the changes in ";
        NotifyDescriptor.Confirmation ask = new NotifyDescriptor.Confirmation(
                "Do you want to " + what + entry.path + "? This cannot be undone.",
                "Discard Changes", NotifyDescriptor.OK_CANCEL_OPTION, NotifyDescriptor.WARNING_MESSAGE);
        if (DialogDisplayer.getDefault().notify(ask) == NotifyDescriptor.OK_OPTION) {
            run(root, () -> GitChanges.discard(root, entry));
        }
    }

}
