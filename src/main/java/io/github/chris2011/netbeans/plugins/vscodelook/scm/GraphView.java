package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.HeaderActions;
import java.awt.BorderLayout;
import java.awt.datatransfer.StringSelection;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import org.netbeans.api.progress.ProgressHandle;
import org.openide.DialogDisplayer;
import org.openide.NotifyDescriptor;
import org.openide.awt.HtmlBrowser;
import org.openide.awt.StatusDisplayer;
import org.openide.util.RequestProcessor;

/**
 * The section "Graph" of Source Control: the commits of the repository whose changes are shown, with their branches. A
 * click opens a commit and shows its files, a double click on a file its difference; older commits come when scrolled to.
 */
public final class GraphView extends JPanel {

    /** Option: the section is there (next start). */
    public static final String SHOWN = "scm.graph";
    /** Option: "auto" (the branch and its remote branch) or "all". */
    public static final String BRANCHES = "scm.graph.branches";
    private static final int PAGE = 150;
    private static final RequestProcessor RP = new RequestProcessor(GraphView.class.getName(), 2);

    private final ScmView view;
    private final DefaultListModel<GraphRow.Item> model = new DefaultListModel<>();
    private final JList<GraphRow.Item> list = new JList<>(model) {
        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public String getToolTipText(MouseEvent e) {
            int i = locationToIndex(e.getPoint());
            return i < 0 ? null : tooltip(getModel().getElementAt(i));
        }
    };
    private final JScrollPane scroll = new JScrollPane(list);
    private final JLabel note = new JLabel();
    private GitChanges.State state;
    private GitLog log;
    private List<GitGraph.Row> rows = List.of();
    private int limit = PAGE;
    /** Something changed while the section was not seen. */
    private boolean old;
    /** The newest reading; results of earlier ones are dropped. */
    private int reading;
    /** Files of the opened commits. */
    private final Map<String, List<GitChanges.Entry>> opened = new HashMap<>();
    private final java.util.prefs.PreferenceChangeListener option = e -> {
        if (BRANCHES.equals(e.getKey())) {
            SwingUtilities.invokeLater(this::read);
        }
    };

    GraphView(ScmView view) {
        super(new BorderLayout());
        this.view = view;
        scroll.setBorder(BorderFactory.createEmptyBorder());
        note.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        note.setVerticalAlignment(JLabel.TOP);
        list.setCellRenderer(new GraphRow());
        list.setPrototypeCellValue(new GraphRow.Item(GitGraph.rows(
                List.of(new GitGraph.Commit(GitGraph.Kind.COMMIT, "0", List.of())), null, null).get(0), null)); // all rows alike
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                popup(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                popup(e);
            }

            @Override
            public void mouseClicked(MouseEvent e) {
                int i = at(e);
                if (i < 0 || !SwingUtilities.isLeftMouseButton(e)) {
                    return;
                }
                GraphRow.Item item = model.get(i);
                if (item.file == null && e.getClickCount() == 1) {
                    open(item.row.commit);
                } else if (item.file != null && e.getClickCount() == 2) {
                    ScmOpen.diff(state.root, item.row.commit, item.file);
                }
            }

            private void popup(MouseEvent e) {
                int i = at(e);
                if (e.isPopupTrigger() && i >= 0 && model.get(i).row.commit.kind == GitGraph.Kind.COMMIT) {
                    list.setSelectedIndex(i);
                    menu(model.get(i)).show(list, e.getX(), e.getY());
                }
            }

            private int at(MouseEvent e) {
                int i = list.locationToIndex(e.getPoint());
                return i >= 0 && list.getCellBounds(i, i).contains(e.getPoint()) ? i : -1;
            }
        };
        list.addMouseListener(mouse);
        scroll.getVerticalScrollBar().addAdjustmentListener(e -> {
            int end = e.getAdjustable().getMaximum() - e.getAdjustable().getVisibleAmount();
            if (log != null && log.more && e.getValue() > 0 && e.getValue() > end - 400 && limit <= log.commits.size()) {
                limit += 2 * PAGE;
                read();
            }
        });
        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing() && old) {
                read();
            }
        });
        Settings.prefs().addPreferenceChangeListener(option);
        say("Reading the commits\u2026");
    }

    void dispose() {
        Settings.prefs().removePreferenceChangeListener(option);
    }

    private void say(String text) {
        note.setText("<html>" + text);
        removeAll();
        add(note, BorderLayout.CENTER);
        revalidate();
        repaint();
    }

    /** The repository shown now, null: none. Call on the EDT after its state was read. */
    void show(GitChanges.State now) {
        if (now == null || state == null || !now.root.equals(state.root)) {
            opened.clear();
            limit = PAGE;
            log = null;
            rows = List.of();
            model.clear();
        }
        state = now;
        if (now == null) {
            say("The open projects are not in a Git repository.");
        } else {
            read();
        }
    }

    /** A repository was read: there may be other commits, also without other changed files. */
    void update(GitChanges.State now) {
        if (state != null && now.root.equals(state.root)) {
            state = now;
            read();
        }
    }

    /** Reads the commits again, when the section is seen. */
    void read() {
        GitChanges.State s = state;
        old = !isShowing();
        if (old || s == null) {
            return;
        }
        int mine = ++reading;
        boolean all = "all".equals(Settings.prefs().get(BRANCHES, "auto"));
        int count = limit;
        RP.post(() -> {
            GitLog l;
            try {
                l = GitLog.read(s.root, s.upstream, all, count);
            } catch (IOException ex) {
                l = null; // before the first commit, too
            }
            GitLog now = l;
            List<GitGraph.Row> r = l == null ? List.of() : GitGraph.rows(l.withChanges(s.ahead, s.behind), l.branch, l.upstream);
            SwingUtilities.invokeLater(() -> {
                if (mine != reading) {
                    return;
                }
                log = now;
                rows = r;
                if (now == null) {
                    say(GitStatusCommand.available() ? "No commits yet." : "The graph needs an installed Git.");
                    return;
                }
                fill();
                if (scroll.getParent() != this) {
                    removeAll();
                    add(scroll, BorderLayout.CENTER);
                    revalidate();
                    repaint();
                }
            });
        });
    }

    private void fill() {
        java.awt.Point at = scroll.getViewport().getViewPosition();
        GraphRow.Item selected = list.getSelectedValue();
        List<GraphRow.Item> items = new ArrayList<>();
        int select = -1;
        for (GitGraph.Row r : rows) {
            if (selected != null && selected.file == null && selected.row.commit.id.equals(r.commit.id)) {
                select = items.size();
            }
            items.add(new GraphRow.Item(r, null));
            for (GitChanges.Entry f : opened.getOrDefault(r.commit.id, List.of())) {
                items.add(new GraphRow.Item(r, f));
            }
        }
        model.clear();
        model.addAll(items);
        if (select >= 0) {
            list.setSelectedIndex(select);
        }
        scroll.validate();
        scroll.getViewport().setViewPosition(at);
    }

    /** Shows or hides the files of a commit. */
    private void open(GitGraph.Commit c) {
        if (c.kind != GitGraph.Kind.COMMIT) {
            return;
        }
        if (opened.remove(c.id) != null) {
            fill();
            return;
        }
        File root = state.root;
        RP.post(() -> {
            try {
                List<GitChanges.Entry> files = GitLog.files(root, c.id);
                SwingUtilities.invokeLater(() -> {
                    if (state != null && root.equals(state.root)) {
                        opened.put(c.id, files);
                        fill();
                    }
                });
            } catch (IOException ex) {
                StatusDisplayer.getDefault().setStatusText(ex.getMessage());
            }
        });
    }

    private static String tooltip(GraphRow.Item item) {
        GitGraph.Commit c = item.row.commit;
        if (item.file != null) {
            return item.file.path;
        }
        if (c.kind != GitGraph.Kind.COMMIT) {
            return c.subject + " " + c.author;
        }
        StringBuilder sb = new StringBuilder("<html><b>").append(escape(c.subject)).append("</b><br>").append(escape(c.author))
                .append(", ").append(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(c.time)))
                .append("<br>").append(id(c));
        c.refs.forEach(r -> sb.append("<br>").append(escape(GitLog.shortName(r))));
        return sb.toString();
    }

    private static String id(GitGraph.Commit c) {
        return c.id.substring(0, Math.min(8, c.id.length()));
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;");
    }

    // ---- commands ---------------------------------------------------------------------------------------

    private JPopupMenu menu(GraphRow.Item item) {
        GitGraph.Commit c = item.row.commit;
        GitChanges.State s = state;
        List<Object> items = new ArrayList<>();
        if (item.file != null) {
            items.add(HeaderActions.action("Open Changes", null, () -> ScmOpen.diff(s.root, c, item.file)));
            items.add(HeaderActions.action("Open File", null, () -> ScmOpen.openFile(item.file.file)));
            items.add(HeaderActions.SEPARATOR);
        }
        items.add(HeaderActions.action("Checkout (Detached)...", null, () -> {
            if (ask("Check out commit " + id(c) + " of " + s.root.getName() + "? No branch is checked out then.", "Checkout")) {
                git(s, "Checkout", "checkout", "--detach", c.id);
            }
        }));
        items.add(HeaderActions.action("Create Branch...", null, () -> {
            String name = input("Name of the new branch at " + id(c) + ":", "Create Branch");
            if (name != null) {
                git(s, "Create Branch", "branch", "--", name, c.id);
            }
        }));
        items.add(HeaderActions.action("Create Tag...", null, () -> {
            String name = input("Name of the new tag at " + id(c) + ":", "Create Tag");
            if (name != null) {
                git(s, "Create Tag", "tag", "--", name, c.id);
            }
        }));
        items.add(HeaderActions.action("Cherry Pick...", null, () -> {
            if (ask("Apply commit " + id(c) + " to the branch '" + s.branch + "'?", "Cherry Pick")) {
                git(s, "Cherry Pick", "cherry-pick", c.id);
            }
        }));
        items.add(HeaderActions.SEPARATOR);
        items.add(HeaderActions.action("Copy Commit ID", null, () -> copy(c.id)));
        items.add(HeaderActions.action("Copy Commit Message", null, () -> copy(c.subject)));
        if (s.web != null) {
            items.add(HeaderActions.SEPARATOR);
            items.add(HeaderActions.action("Open on GitHub", null, () -> {
                try {
                    HtmlBrowser.URLDisplayer.getDefault().showURL(new java.net.URI(s.web + "/commit/" + c.id).toURL());
                } catch (java.net.URISyntaxException | java.net.MalformedURLException ex) {
                    StatusDisplayer.getDefault().setStatusText("No page for " + id(c));
                }
            }));
        }
        JPopupMenu menu = new JPopupMenu();
        HeaderActions.fill(menu, items);
        return menu;
    }

    private static void copy(String s) {
        java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(s), null);
    }

    private static boolean ask(String text, String title) {
        return DialogDisplayer.getDefault().notify(new NotifyDescriptor.Confirmation(text, title,
                NotifyDescriptor.OK_CANCEL_OPTION)) == NotifyDescriptor.OK_OPTION;
    }

    private static String input(String text, String title) {
        NotifyDescriptor.InputLine line = new NotifyDescriptor.InputLine(text, title);
        return DialogDisplayer.getDefault().notify(line) == NotifyDescriptor.OK_OPTION && !line.getInputText().isBlank()
                ? line.getInputText().trim() : null;
    }

    private void git(GitChanges.State s, String what, String... args) {
        RP.post(() -> {
            ProgressHandle progress = ProgressHandle.createHandle(what + ": " + s.root.getName());
            progress.start();
            try {
                GitStatusCommand.run(s.root, args);
            } catch (IOException ex) {
                DialogDisplayer.getDefault().notifyLater(new NotifyDescriptor.Message(ex.getMessage(),
                        NotifyDescriptor.ERROR_MESSAGE));
            } finally {
                progress.finish();
                view.refresh(s.root);
                SwingUtilities.invokeLater(this::read);
            }
        });
    }

    /** "Fetch", "Pull" and "Push" of the section's header. */
    void remote(String command) {
        GitChanges.State s = state;
        if (s == null) {
            return;
        }
        if (!GitStatusCommand.available()) {
            DialogDisplayer.getDefault().notify(new NotifyDescriptor.Message("This needs an installed Git."));
        } else if (command.equals("Fetch")) {
            git(s, "Fetch", "fetch", "--all", "--prune");
        } else if (s.upstream == null) {
            view.synchronize(s); // offers to publish the branch
        } else {
            git(s, command, command.toLowerCase(java.util.Locale.ROOT));
        }
    }

    /** Scrolls to the checked out commit. */
    void current() {
        for (int i = 0; i < model.size(); i++) {
            if (model.get(i).row.commit.head) {
                list.setSelectedIndex(i);
                list.ensureIndexIsVisible(i);
                return;
            }
        }
    }

    /** E2E: opens the commit in a row, as a click does. */
    public void openRow(int index) {
        open(model.get(index).row.commit);
    }

    /** E2E: the rows as text, "lane subject [branches]". */
    public String report() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < model.size(); i++) {
            GraphRow.Item it = model.get(i);
            sb.append(it.file != null ? "file " + it.file.path : it.row.lane + " " + it.row.commit.subject + " "
                    + it.row.commit.refs.stream().map(GitLog::shortName).collect(java.util.stream.Collectors.toList())).append("; ");
        }
        return sb.length() == 0 ? note.getText() : sb.toString();
    }
}
