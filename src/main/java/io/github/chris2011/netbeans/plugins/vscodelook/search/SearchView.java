package io.github.chris2011.netbeans.plugins.vscodelook.search;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.common.GeneratedFolders;
import io.github.chris2011.netbeans.plugins.vscodelook.common.StyledText;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreeCellRenderer;
import javax.swing.tree.TreePath;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ProjectUtils;
import org.netbeans.api.project.SourceGroup;
import org.netbeans.api.project.Sources;
import org.netbeans.api.queries.FileEncodingQuery;
import org.netbeans.api.queries.SharabilityQuery;
import org.netbeans.api.queries.VisibilityQuery;
import org.openide.cookies.LineCookie;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.text.Line;
import org.openide.util.RequestProcessor;

/** The Search view of the side bar: input, options and a result tree, like VS Code's search (SPEC.md 2.4). */
public final class SearchView extends JPanel {

    public static final RequestProcessor RP = new RequestProcessor(SearchView.class.getName(), 1, true);
    public static final int MAX_RESULTS = 10_000;
    /** NetBeans' scope of all open projects: here the projects of this window. */
    public static final String OPEN_PROJECTS = "open projects";
    public final javax.swing.JComboBox<Object> scopeBox = new javax.swing.JComboBox<>();
    private org.netbeans.api.search.ui.ScopeController scope;

    public final DefaultMutableTreeNode root = new DefaultMutableTreeNode();
    final DefaultTreeModel model = new DefaultTreeModel(root);
    private final Timer debounce = new Timer(300, e -> search());
    private RequestProcessor.Task running;
    /** Bumped per search, so results of a cancelled search that arrive late are dropped. */
    private volatile int generation;

    public SearchView() {
        initComponents();
        debounce.setRepeats(false);
        query.putClientProperty("JTextField.placeholderText", "Search");
        includes.putClientProperty("JTextField.placeholderText", "files to include (e.g. *.java, src/**)");
        excludes.putClientProperty("JTextField.placeholderText", "files to exclude");
        query.addActionListener(e -> search());
        DocumentListener changed = new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                debounce.restart();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                debounce.restart();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                debounce.restart();
            }
        };
        query.getDocument().addDocumentListener(changed);
        includes.getDocument().addDocumentListener(changed);
        excludes.getDocument().addDocumentListener(changed);
        for (JToggleButton b : new JToggleButton[] {matchCase, wholeWord, regex}) {
            b.putClientProperty("JButton.buttonType", "toolBarButton");
            b.addActionListener(e -> search());
        }
        form.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        // replace (VS Code: the chevron left of the search field shows the replace row)
        replaceToggle.putClientProperty("JButton.buttonType", "toolBarButton");
        replaceField.putClientProperty("JTextField.placeholderText", "Replace");
        replaceToggle.addActionListener(e -> showReplace(replaceToggle.isSelected()));
        replaceAllButton.addActionListener(e -> replaceAll(null));
        replaceField.getInputMap().put(javax.swing.KeyStroke.getKeyStroke("ctrl alt ENTER"), "replaceAll");
        replaceField.getActionMap().put("replaceAll", new javax.swing.AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                replaceAll(null);
            }
        });
        showReplace(false);
        scopes();


        tree.setCellRenderer(new ResultCell());
        if (tree.getRowHeight() <= 0) {
            tree.setRowHeight(22);
        }
        tree.setLargeModel(true); // with rows of one height nothing has to be measured: up to 10,000 of them
        tree.setScrollsOnExpand(false); // an opened folder stays where it was clicked
        tree.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                popup(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                popup(e);
            }

            private void popup(MouseEvent e) {
                TreePath path = tree.getPathForLocation(e.getX(), e.getY());
                if (!e.isPopupTrigger() || path == null) {
                    return;
                }
                Object hit = ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
                FileHit file = hit instanceof FileHit ? (FileHit) hit : hit instanceof LineHit ? ((LineHit) hit).file : null;
                if (file != null) {
                    javax.swing.JPopupMenu menu = new javax.swing.JPopupMenu();
                    javax.swing.JMenuItem item = new javax.swing.JMenuItem("Replace All in File");
                    item.addActionListener(a -> replaceAll(file));
                    menu.add(item);
                    menu.show(tree, e.getX(), e.getY());
                }
            }

            @Override
            public void mouseClicked(MouseEvent e) {
                TreePath path = tree.getPathForLocation(e.getX(), e.getY());
                if (path != null) {
                    Object hit = ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
                    if (hit instanceof LineHit) {
                        open(((LineHit) hit).file.file, ((LineHit) hit).match);
                    }
                }
            }
        });
        scroll.setBorder(BorderFactory.createEmptyBorder());
        io.github.chris2011.netbeans.plugins.vscodelook.common.Spacing.tree(tree);
    }

    void showReplace(boolean show) {
        replaceToggle.setSelected(show);
        replaceToggle.setText("");
        replaceToggle.setIcon(io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons.text(
                show ? "chevron-down" : "chevron-right", 16));
        replaceField.setVisible(show);
        replaceAllButton.setVisible(show);
        form.revalidate();
        if (show) {
            replaceField.requestFocusInWindow();
        }
    }

    /** The files in the results, or just {@code only}. */
    private java.util.List<FileHit> resultFiles(FileHit only) {
        java.util.List<FileHit> files = new java.util.ArrayList<>();
        if (only != null) {
            files.add(only);
            return files;
        }
        java.util.Enumeration<javax.swing.tree.TreeNode> all = root.depthFirstEnumeration();
        while (all.hasMoreElements()) {
            Object o = ((DefaultMutableTreeNode) all.nextElement()).getUserObject();
            if (o instanceof FileHit) {
                files.add((FileHit) o);
            }
        }
        return files;
    }

    /** Replaces the matches in all result files (or one), after asking like VS Code; then searches again. */
    public void replaceAll(FileHit only) {
        Pattern pattern = TextSearch.compile(query.getText(), matchCase.isSelected(), wholeWord.isSelected(), regex.isSelected());
        java.util.List<FileHit> files = resultFiles(only);
        if (pattern == null || files.isEmpty()) {
            return;
        }
        int matches = files.stream().mapToInt(f -> f.matches.size()).sum();
        String with = replaceField.getText();
        if (confirmReplace) {
            org.openide.NotifyDescriptor.Confirmation ask = new org.openide.NotifyDescriptor.Confirmation(
                    "Replace " + matches + " occurrence" + (matches == 1 ? "" : "s") + " across " + files.size() + " file"
                    + (files.size() == 1 ? "" : "s") + " with '" + with + "'?", "Replace All",
                    org.openide.NotifyDescriptor.OK_CANCEL_OPTION, org.openide.NotifyDescriptor.QUESTION_MESSAGE);
            if (org.openide.DialogDisplayer.getDefault().notify(ask) != org.openide.NotifyDescriptor.OK_OPTION) {
                return;
            }
        }
        boolean rx = regex.isSelected();
        status.setText("Replacing\u2026");
        RP.post(() -> {
            int done = 0;
            StringBuilder failed = new StringBuilder();
            for (FileHit f : files) {
                try {
                    done += TextReplace.replaceIn(f.file, pattern, with, rx);
                } catch (java.io.IOException | RuntimeException ex) {
                    failed.append("\n").append(f.path).append(": ").append(ex.getMessage());
                }
            }
            int replaced = done;
            javax.swing.SwingUtilities.invokeLater(() -> {
                search();
                lastReplaced = replaced;
                if (failed.length() > 0) {
                    org.openide.DialogDisplayer.getDefault().notifyLater(new org.openide.NotifyDescriptor.Message(
                            "Not replaced in:" + failed, org.openide.NotifyDescriptor.WARNING_MESSAGE));
                }
            });
        });
    }

    /** Off in tests: no confirmation dialog. */
    public boolean confirmReplace = true;
    /** Replacements of the last Replace All (tests, E2E). */
    public volatile int lastReplaced = -1;

    public static JToggleButton toggle(String text, String tooltip) {
        JToggleButton b = new JToggleButton(text);
        b.setToolTipText(tooltip);
        b.putClientProperty("JButton.buttonType", "toolBarButton");
        b.setFocusable(false);
        return b;
    }

    /** "files to include" (E2E). */
    public String scope() {
        return includes.getText();
    }

    /** Searches only in {@code include} ("files to include"); the text stays and is selected for typing over it. */
    public void searchIn(String include) {
        includes.setText(include);
        query.selectAll();
        query.requestFocusInWindow();
        search();
    }

    /** Starts a search with the current input; a running one is cancelled. */
    public void search() {
        Pattern pattern = TextSearch.compile(query.getText(), matchCase.isSelected(), wholeWord.isSelected(),
                regex.isSelected());
        if (running != null) {
            running.cancel();
        }
        int gen = ++generation;
        root.removeAllChildren();
        model.reload();
        folders.clear();
        found = new java.util.concurrent.ConcurrentLinkedQueue<>();
        flush.stop();
        if (pattern == null) {
            status.setText(query.getText().isEmpty() ? " " : "Invalid regular expression");
            return;
        }
        status.setText("Searching…");
        String inc = includes.getText();
        String exc = excludes.getText();
        Project[] projects = ProjectScope.of(this).projects(); // only this window's
        // NetBeans' other scopes (Find in Projects): their files; open projects stay this window's
        org.netbeans.api.search.provider.SearchInfo info = scope == null || OPEN_PROJECTS.equals(scope.getSelectedScopeId())
                ? null : scope.getSearchInfo();
        java.util.Queue<FileHit> into = found;
        flush.start();
        running = RP.post(() -> run(projects, info, pattern, inc, exc, gen, into));
    }

    /** A file to look into. */
    private static final class Candidate {
        final FileObject file;
        final String folder;

        Candidate(FileObject file, String folder) {
            this.file = file;
            this.folder = folder;
        }
    }

    /** Runs off the EDT: lists the files, then reads them in parallel (most of the time goes into opening them). */
    private void run(Project[] projects, org.netbeans.api.search.provider.SearchInfo info, Pattern pattern, String inc,
            String exc, int gen, java.util.Queue<FileHit> into) {
        java.util.concurrent.atomic.AtomicInteger total = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger files = new java.util.concurrent.atomic.AtomicInteger();
        (info == null ? candidates(projects, inc, exc, gen) : candidates(info, inc, exc, gen)).parallelStream().forEach(c -> {
            int left = MAX_RESULTS - total.get();
            if (gen != generation || left <= 0) {
                return;
            }
            List<TextSearch.Match> hits = matches(c.file, pattern, left);
            // asked for the few files with a match only: it takes longer than the search
            if (!hits.isEmpty() && SharabilityQuery.getSharability(c.file) != SharabilityQuery.Sharability.NOT_SHARABLE) {
                total.addAndGet(hits.size());
                files.incrementAndGet();
                into.add(new FileHit(c.file, c.folder, hits));
            }
        });
        finished(total.get(), files.get(), gen);
    }

    private List<Candidate> candidates(Project[] projects, String inc, String exc, int gen) {
        List<Candidate> out = new ArrayList<>();
        java.util.Set<FileObject> seen = new java.util.HashSet<>(); // a project inside another one
        for (Project p : projects) {
            String name = ProjectUtils.getInformation(p).getDisplayName();
            String folder = p.getProjectDirectory().getNameExt();
            for (SourceGroup g : ProjectUtils.getSources(p).getSourceGroups(Sources.TYPE_GENERIC)) {
                List<FileObject> todo = new ArrayList<>(List.of(g.getRootFolder()));
                while (!todo.isEmpty() && gen == generation) {
                    FileObject dir = todo.remove(todo.size() - 1);
                    if (!seen.add(dir) || GeneratedFolders.is(dir.getNameExt()) && !dir.equals(g.getRootFolder())
                            || SharabilityQuery.getSharability(dir) == SharabilityQuery.Sharability.NOT_SHARABLE) {
                        continue;
                    }
                    String at = FileUtil.getRelativePath(g.getRootFolder(), dir);
                    for (FileObject fo : dir.getChildren()) {
                        if (!VisibilityQuery.getDefault().isVisible(fo)) {
                            continue;
                        }
                        if (fo.isFolder()) {
                            todo.add(fo);
                        } else if (fo.getSize() <= TextSearch.MAX_FILE_SIZE && TextSearch.included(folder,
                                at.isEmpty() ? fo.getNameExt() : at + "/" + fo.getNameExt(), inc, exc)) {
                            out.add(new Candidate(fo, name + "/" + at));
                        }
                    }
                }
            }
        }
        return out;
    }

    /** The files of one of NetBeans' scopes, by project and folder as the others. */
    private List<Candidate> candidates(org.netbeans.api.search.provider.SearchInfo info, String inc, String exc, int gen) {
        List<Candidate> out = new ArrayList<>();
        if (!info.canSearch()) {
            return out;
        }
        java.util.concurrent.atomic.AtomicBoolean stop = new java.util.concurrent.atomic.AtomicBoolean();
        for (FileObject fo : info.getFilesToSearch(org.netbeans.api.search.SearchScopeOptions.create(),
                new org.netbeans.api.search.provider.SearchListener() {
                }, stop)) {
            if (gen != generation) {
                stop.set(true);
                break;
            }
            Project p = org.netbeans.api.project.FileOwnerQuery.getOwner(fo);
            FileObject base = p != null ? p.getProjectDirectory() : fo.getParent();
            String rel = base == null ? null : FileUtil.getRelativePath(base, fo);
            if (rel == null || fo.isFolder() || fo.getSize() > TextSearch.MAX_FILE_SIZE
                    || !TextSearch.included(base.getNameExt(), rel, inc, exc)) {
                continue;
            }
            String name = p != null ? ProjectUtils.getInformation(p).getDisplayName() : base.getNameExt();
            int slash = rel.lastIndexOf('/');
            out.add(new Candidate(fo, name + "/" + (slash < 0 ? "" : rel.substring(0, slash))));
        }
        return out;
    }

    /** NetBeans' scopes of Find in Projects: open projects, main and current project, selection, open files, folders. */
    private void scopes() {
        scopeBox.setName("search.scope");
        scopeBox.setToolTipText("Scope");
        scope = org.netbeans.api.search.ui.ComponentUtils.adjustComboForScope(scopeBox, OPEN_PROJECTS);
        scopeBox.addActionListener(e -> {
            if (!query.getText().isEmpty()) {
                search();
            }
        });
        java.awt.GridBagLayout grid = (java.awt.GridBagLayout) form.getLayout();
        for (Component c : new Component[] {includes, excludes, status}) { // below the scope
            java.awt.GridBagConstraints g = grid.getConstraints(c);
            g.gridy++;
            grid.setConstraints(c, g);
        }
        java.awt.GridBagConstraints g = new java.awt.GridBagConstraints();
        g.gridx = 1;
        g.gridy = 2;
        g.gridwidth = 4;
        g.fill = java.awt.GridBagConstraints.HORIZONTAL;
        g.weightx = 1.0;
        g.insets = new java.awt.Insets(2, 0, 2, 0);
        form.add(scopeBox, g);
    }

    /** The scope chosen (E2E). */
    public String scopeId() {
        return scope == null ? OPEN_PROJECTS : scope.getSelectedScopeId();
    }

    private void finished(int count, int fileCount, int gen) {
        SwingUtilities.invokeLater(() -> {
            if (gen != generation) {
                return;
            }
            flush.stop();
            tidyResults(gen, () -> status.setText(count == 0 ? "No results found"
                    : count + " result" + (count == 1 ? "" : "s") + " in " + fileCount + " file" + (fileCount == 1 ? "" : "s")
                    + (count >= MAX_RESULTS ? " (stopped at " + MAX_RESULTS + ")" : "")));
        });
    }

    public static List<TextSearch.Match> matches(FileObject fo, Pattern pattern, int limit) {
        try {
            byte[] content = fo.asBytes();
            if (TextSearch.looksBinary(content) || !TextSearch.mayMatch(content, pattern)) {
                return List.of(); // most files end here, without asking NetBeans for their encoding
            }
            return TextSearch.find(pattern, new String(content, FileEncodingQuery.getEncoding(fo)), limit);
        } catch (IOException ex) {
            return List.of();
        }
    }

    /** A row of the results; the tree paints the selection itself. */
    private static final class ResultCell implements TreeCellRenderer {
        private final StyledText cell = new StyledText();

        ResultCell() {
            cell.setBorder(BorderFactory.createEmptyBorder(1, 2, 1, 2));
        }

        @Override
        public Component getTreeCellRendererComponent(JTree t, Object value, boolean sel, boolean expanded, boolean leaf,
                int row, boolean focus) {
            cell.setFont(t.getFont());
            java.awt.Color selected = sel ? javax.swing.UIManager.getColor(
                    t.isFocusOwner() ? "Tree.selectionForeground" : "Tree.selectionInactiveForeground") : null;
            cell.setForeground(selected != null ? selected : t.getForeground());
            Object o = ((DefaultMutableTreeNode) value).getUserObject();
            if (o instanceof LineHit) {
                ((LineHit) o).show(cell, sel);
            } else if (o instanceof FileHit) {
                ((FileHit) o).show(cell, sel);
            } else {
                cell.clear(io.github.chris2011.netbeans.plugins.vscodelook.common.FileIcons.folder(expanded))
                        .add(String.valueOf(o), null, false);
            }
            return cell;
        }
    }

    /** A folder of the results: project, then the folders down to the files (chains compacted to "a/b/c"). */
    static final class Folder {
        final String path;
        final String name;

        Folder(String path, String name) {
            this.path = path;
            this.name = name;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    /** Folder nodes of the running search by their path. */
    private final java.util.Map<String, DefaultMutableTreeNode> folders = new java.util.HashMap<>();
    /** Found and not shown yet; a search has its own, so late hits of a cancelled one go nowhere. */
    private java.util.Queue<FileHit> found = new java.util.concurrent.ConcurrentLinkedQueue<>();
    /** The longest the tree may keep the EDT at a time: below one frame. */
    private static final long SLICE = 8_000_000;
    /** Shows what was found, a slice at a time, not file by file. */
    private final Timer flush = new Timer(50, e -> showFound());

    private void showFound() {
        long end = System.nanoTime() + SLICE;
        while (System.nanoTime() < end && !found.isEmpty()) {
            tree.expandPath(new TreePath(addResult(found.poll(), model::insertNodeInto).getPath()));
        }
    }

    /** How a node gets into the tree: with or without telling the view. */
    private interface Insert {
        void into(DefaultMutableTreeNode node, DefaultMutableTreeNode parent, int index);
    }

    /** A result file goes under its folders (made as needed), like VS Code's search results as a tree. */
    private DefaultMutableTreeNode addResult(FileHit hit, Insert insert) {
        DefaultMutableTreeNode parent = root;
        StringBuilder at = new StringBuilder(hit.path.length());
        for (String part : hit.path.split("/")) {
            if (part.isEmpty()) {
                continue;
            }
            at.append(at.length() == 0 ? "" : "/").append(part);
            String path = at.toString();
            DefaultMutableTreeNode next = folders.get(path);
            if (next == null) {
                next = new DefaultMutableTreeNode(new Folder(path, part));
                folders.put(path, next);
                insert.into(next, parent, parent.getChildCount());
            }
            parent = next;
        }
        DefaultMutableTreeNode fileNode = new DefaultMutableTreeNode(hit);
        for (TextSearch.Match m : hit.matches) {
            fileNode.add(new DefaultMutableTreeNode(new LineHit(hit, m)));
        }
        insert.into(fileNode, parent, parent.getChildCount());
        return fileNode;
    }

    /** Search done: chains of single folders become one node, folders first, everything by name, all open. */
    private void tidyResults(int gen, Runnable done) {
        while (!found.isEmpty()) {
            addResult(found.poll(), (node, parent, index) -> parent.insert(node, index)); // reloaded below
        }
        folders.clear();
        compactAndSort(root);
        model.reload();
        List<DefaultMutableTreeNode> files = new ArrayList<>();
        collectFiles(root, files);
        open(files.iterator(), gen, done);
    }

    /** Opens the files and the folders above them in slices, other events in between. */
    private void open(java.util.Iterator<DefaultMutableTreeNode> files, int gen, Runnable done) {
        if (gen != generation) {
            return; // another search took the tree
        }
        long end = System.nanoTime() + SLICE;
        while (System.nanoTime() < end && files.hasNext()) {
            tree.expandPath(new TreePath(files.next().getPath()));
        }
        if (files.hasNext()) {
            SwingUtilities.invokeLater(() -> open(files, gen, done));
        } else {
            done.run();
        }
    }

    private static void collectFiles(DefaultMutableTreeNode node, List<DefaultMutableTreeNode> files) {
        for (int i = 0; i < node.getChildCount(); i++) {
            DefaultMutableTreeNode c = (DefaultMutableTreeNode) node.getChildAt(i);
            if (c.getUserObject() instanceof FileHit) {
                files.add(c);
            } else {
                collectFiles(c, files);
            }
        }
    }

    private static void compactAndSort(DefaultMutableTreeNode node) {
        java.util.List<DefaultMutableTreeNode> children = new java.util.ArrayList<>();
        for (int i = 0; i < node.getChildCount(); i++) {
            children.add((DefaultMutableTreeNode) node.getChildAt(i));
        }
        for (DefaultMutableTreeNode c : children) {
            while (c.getUserObject() instanceof Folder && c.getChildCount() == 1
                    && ((DefaultMutableTreeNode) c.getChildAt(0)).getUserObject() instanceof Folder
                    && c.getParent() != null && ((DefaultMutableTreeNode) c.getParent()).getParent() != null) { // projects stay
                DefaultMutableTreeNode only = (DefaultMutableTreeNode) c.getChildAt(0);
                Folder inner = (Folder) only.getUserObject();
                c.setUserObject(new Folder(inner.path, ((Folder) c.getUserObject()).name + "/" + inner.name));
                c.remove(only);
                while (only.getChildCount() > 0) {
                    c.add((DefaultMutableTreeNode) only.getChildAt(0));
                }
            }
            if (!(c.getUserObject() instanceof FileHit)) {
                compactAndSort(c);
            }
        }
        children.sort(java.util.Comparator.comparing((DefaultMutableTreeNode c) -> !(c.getUserObject() instanceof Folder))
                .thenComparing(c -> c.getUserObject() instanceof FileHit ? ((FileHit) c.getUserObject()).file.getNameExt()
                        : String.valueOf(c.getUserObject()), String.CASE_INSENSITIVE_ORDER));
        node.removeAllChildren();
        children.forEach(node::add);
    }

    /** Files in the results (E2E, Replace All). */
    public int fileCount() {
        return resultFiles(null).size();
    }

    public static void open(FileObject file, TextSearch.Match match) {
        open(file, match.line, match.column);
    }

    /** Opens a file at a line (from 1) and column (from 0). */
    public static void open(FileObject file, int line, int column) {
        try {
            LineCookie lines = DataObject.find(file).getLookup().lookup(LineCookie.class);
            if (lines != null) {
                lines.getLineSet().getOriginal(line - 1)
                        .show(Line.ShowOpenType.OPEN, Line.ShowVisibilityType.FOCUS, column);
            }
        } catch (IOException | IndexOutOfBoundsException ex) {
            // file gone or changed since the search: nothing to show
        }
    }

    /** Secondary text color (paths), from the theme. */
    public static java.awt.Color mutedColor() {
        return Colors.color("VSCodeLook.descriptionForeground", "#8C8C8C", "#606060");
    }

    public static String muted() {
        return Colors.hex("VSCodeLook.descriptionForeground", "#8C8C8C", "#606060");
    }

    public static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /** This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {
        java.awt.GridBagConstraints gridBagConstraints;

        form = new javax.swing.JPanel();
        replaceToggle = new javax.swing.JToggleButton();
        query = new javax.swing.JTextField();
        matchCase = new javax.swing.JToggleButton();
        wholeWord = new javax.swing.JToggleButton();
        regex = new javax.swing.JToggleButton();
        replaceField = new javax.swing.JTextField();
        replaceAllButton = new javax.swing.JButton();
        includes = new javax.swing.JTextField();
        excludes = new javax.swing.JTextField();
        status = new javax.swing.JLabel();
        scroll = new javax.swing.JScrollPane();
        tree = new javax.swing.JTree(model);

        setLayout(new java.awt.BorderLayout());

        form.setLayout(new java.awt.GridBagLayout());
        replaceToggle.setText("›");
        replaceToggle.setToolTipText("Toggle Replace");
        replaceToggle.setFocusable(false);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.insets = new java.awt.Insets(2, 0, 2, 2);
        form.add(replaceToggle, gridBagConstraints);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.fill = 2;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(2, 0, 2, 0);
        form.add(query, gridBagConstraints);

        matchCase.setText("Aa");
        matchCase.setToolTipText("Match Case");
        matchCase.setFocusable(false);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.insets = new java.awt.Insets(2, 0, 2, 0);
        form.add(matchCase, gridBagConstraints);

        wholeWord.setText("ab");
        wholeWord.setToolTipText("Match Whole Word");
        wholeWord.setFocusable(false);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 3;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.insets = new java.awt.Insets(2, 0, 2, 0);
        form.add(wholeWord, gridBagConstraints);

        regex.setText(".*");
        regex.setToolTipText("Use Regular Expression");
        regex.setFocusable(false);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 4;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.insets = new java.awt.Insets(2, 0, 2, 0);
        form.add(regex, gridBagConstraints);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.fill = 2;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(2, 0, 2, 0);
        form.add(replaceField, gridBagConstraints);

        replaceAllButton.setText("Replace All");
        replaceAllButton.setToolTipText("Replace All (Ctrl+Alt+Enter)");
        replaceAllButton.setFocusable(false);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.gridwidth = 3;
        gridBagConstraints.fill = 2;
        gridBagConstraints.insets = new java.awt.Insets(2, 0, 2, 0);
        form.add(replaceAllButton, gridBagConstraints);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.gridwidth = 4;
        gridBagConstraints.fill = 2;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(2, 0, 2, 0);
        form.add(includes, gridBagConstraints);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.gridwidth = 4;
        gridBagConstraints.fill = 2;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(2, 0, 2, 0);
        form.add(excludes, gridBagConstraints);

        status.setText(" ");
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 4;
        gridBagConstraints.gridwidth = 4;
        gridBagConstraints.fill = 2;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(2, 0, 2, 0);
        form.add(status, gridBagConstraints);

        add(form, java.awt.BorderLayout.NORTH);

        tree.setRootVisible(false);
        tree.setShowsRootHandles(true);
        scroll.setViewportView(tree);

        add(scroll, java.awt.BorderLayout.CENTER);
    }// </editor-fold>//GEN-END:initComponents

    // Variables declaration - do not modify//GEN-BEGIN:variables
    javax.swing.JPanel form;
    javax.swing.JToggleButton replaceToggle;
    public javax.swing.JTextField query;
    javax.swing.JToggleButton matchCase;
    javax.swing.JToggleButton wholeWord;
    javax.swing.JToggleButton regex;
    public javax.swing.JTextField replaceField;
    public javax.swing.JButton replaceAllButton;
    javax.swing.JTextField includes;
    javax.swing.JTextField excludes;
    public javax.swing.JLabel status;
    javax.swing.JScrollPane scroll;
    javax.swing.JTree tree;
    // End of variables declaration//GEN-END:variables
}
