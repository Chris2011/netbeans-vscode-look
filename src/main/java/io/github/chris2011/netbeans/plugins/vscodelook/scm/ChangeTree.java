package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import io.github.chris2011.netbeans.plugins.vscodelook.common.FileIcons;
import io.github.chris2011.netbeans.plugins.vscodelook.common.StyledText;
import io.github.chris2011.netbeans.plugins.vscodelook.search.SearchView;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.awt.Color;
import java.awt.Component;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JMenu;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.event.TreeExpansionEvent;
import javax.swing.event.TreeExpansionListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreeCellRenderer;
import javax.swing.tree.TreePath;
import org.openide.DialogDisplayer;
import org.openide.NotifyDescriptor;

/**
 * The changes of the selected repository as one tree inside the commit area (like VS Code): the groups
 * "Staged Changes" (only when something is staged) and "Changes" are its top nodes, below them the folders (nested,
 * chains of single folders compacted to "a/b/c", NetBeans' folder icon) and the files with NetBeans' file icons.
 * As a list (option "View as List") the files sit directly under the groups with their folder as a hint.
 * At the right of a row are its status and, under the mouse, its actions ({@link ChangeRows}).
 * A click on a file shows its diff; context menus stage, unstage and discard files, folders or whole groups, and add
 * untracked files and folders to .gitignore.
 */
public final class ChangeTree {

    /** A top node: staged or not, with its entries. */
    static final class Group {
        final boolean staged;
        final List<GitChanges.Entry> entries;

        Group(boolean staged, List<GitChanges.Entry> entries) {
            this.staged = staged;
            this.entries = entries;
        }

        String key() {
            return staged ? "scm.tree.staged" : "scm.tree.changes";
        }

        String title() {
            return staged ? "Staged Changes" : "Changes";
        }

        @Override
        public String toString() {
            return title() + "  " + entries.size();
        }
    }

    /** A folder node: its path relative to the repository ("src/main" when compacted), shown by its last part(s). */
    static final class Folder {
        final String path;
        String name;

        Folder(String path, String name) {
            this.path = path;
            this.name = name;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    static final String TREE_PREF = "scm.changes.viewAsTree";
    /** Folders the user closed, by group and path (all others are open). */
    private static final java.util.Set<String> CLOSED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private ChangeTree() {
    }

    /** View as tree (default) or as list. */
    public static boolean treeMode() {
        return Settings.prefs().getBoolean(TREE_PREF, true);
    }

    public static void setTreeMode(boolean tree) {
        Settings.prefs().putBoolean(TREE_PREF, tree);
    }

    /** The tree model as shown. */
    static DefaultMutableTreeNode model(GitChanges.State state) {
        return model(state, treeMode());
    }

    /** The tree model: the groups, then folders (tree) or the files directly (list) (tests). */
    static DefaultMutableTreeNode model(GitChanges.State state, boolean tree) {
        DefaultMutableTreeNode root = new DefaultMutableTreeNode();
        if (!state.staged.isEmpty()) {
            root.add(group(new Group(true, state.staged), tree));
        }
        root.add(group(new Group(false, state.changes), tree));
        return root;
    }

    private static DefaultMutableTreeNode group(Group g, boolean tree) {
        DefaultMutableTreeNode node = new DefaultMutableTreeNode(g);
        if (!tree) {
            g.entries.forEach(e -> node.add(new DefaultMutableTreeNode(e, false)));
            return node;
        }
        java.util.Map<String, DefaultMutableTreeNode> folders = new java.util.HashMap<>();
        for (GitChanges.Entry e : g.entries) {
            DefaultMutableTreeNode parent = node;
            String[] parts = e.path.split("/");
            StringBuilder at = new StringBuilder();
            for (int i = 0; i < parts.length - 1; i++) {
                at.append(i == 0 ? "" : "/").append(parts[i]);
                DefaultMutableTreeNode p = parent;
                String name = parts[i];
                parent = folders.computeIfAbsent(at.toString(), k -> {
                    DefaultMutableTreeNode f = new DefaultMutableTreeNode(new Folder(k, name));
                    p.add(f);
                    return f;
                });
            }
            parent.add(new DefaultMutableTreeNode(e, false));
        }
        compactAndSort(node);
        return node;
    }

    /** Folders first, then files, each by name; a folder whose only child is a folder becomes one node "a/b". */
    private static void compactAndSort(DefaultMutableTreeNode node) {
        List<DefaultMutableTreeNode> children = new ArrayList<>();
        for (int i = 0; i < node.getChildCount(); i++) {
            children.add((DefaultMutableTreeNode) node.getChildAt(i));
        }
        for (DefaultMutableTreeNode c : children) {
            while (c.getUserObject() instanceof Folder && c.getChildCount() == 1
                    && ((DefaultMutableTreeNode) c.getChildAt(0)).getUserObject() instanceof Folder) {
                DefaultMutableTreeNode only = (DefaultMutableTreeNode) c.getChildAt(0);
                Folder outer = (Folder) c.getUserObject();
                Folder inner = (Folder) only.getUserObject();
                c.setUserObject(new Folder(inner.path, outer.name + "/" + inner.name));
                c.remove(only);
                while (only.getChildCount() > 0) {
                    c.add((DefaultMutableTreeNode) only.getChildAt(0));
                }
            }
            compactAndSort(c);
        }
        children.sort(java.util.Comparator
                .comparing((DefaultMutableTreeNode c) -> !(c.getUserObject() instanceof Folder))
                .thenComparing(c -> String.valueOf(c.getUserObject() instanceof GitChanges.Entry
                        ? name((GitChanges.Entry) c.getUserObject()) : c.getUserObject()), String.CASE_INSENSITIVE_ORDER));
        node.removeAllChildren();
        children.forEach(node::add);
    }

    static String name(GitChanges.Entry e) {
        return e.path.substring(e.path.lastIndexOf('/') + 1);
    }

    /** The group a node belongs to. */
    static Group groupOf(DefaultMutableTreeNode node) {
        for (DefaultMutableTreeNode n = node; n != null; n = (DefaultMutableTreeNode) n.getParent()) {
            if (n.getUserObject() instanceof Group) {
                return (Group) n.getUserObject();
            }
        }
        return null;
    }

    /** The files below a node (a folder: all files in it and its subfolders). */
    static List<GitChanges.Entry> entriesBelow(DefaultMutableTreeNode node) {
        List<GitChanges.Entry> out = new ArrayList<>();
        java.util.Enumeration<javax.swing.tree.TreeNode> all = node.depthFirstEnumeration();
        while (all.hasMoreElements()) {
            Object o = ((DefaultMutableTreeNode) all.nextElement()).getUserObject();
            if (o instanceof GitChanges.Entry) {
                out.add((GitChanges.Entry) o);
            }
        }
        return out;
    }

    private static String closedKey(DefaultMutableTreeNode node) {
        return groupOf(node).key() + ":" + ((Folder) node.getUserObject()).path;
    }

    public static JScrollPane create(ScmView view, GitChanges.State state) {
        DefaultMutableTreeNode root = model(state);
        ChangeRows tree = new ChangeRows(new DefaultTreeModel(root));
        tree.setRootVisible(false);
        tree.setShowsRootHandles(true);
        boolean treeMode = treeMode();
        Renderer renderer = new Renderer(treeMode);
        tree.setCellRenderer(renderer);
        tree.setRowHeight(renderer.rowHeight(tree));
        tree.setLargeModel(true); // rows of one height: nothing to measure with thousands of changes
        for (int i = 0; i < root.getChildCount(); i++) {
            DefaultMutableTreeNode g = (DefaultMutableTreeNode) root.getChildAt(i);
            if (Settings.expanded(((Group) g.getUserObject()).key(), true)) {
                expandOpen(tree, g);
            }
        }
        tree.addTreeExpansionListener(new TreeExpansionListener() {
            @Override
            public void treeExpanded(TreeExpansionEvent e) {
                remember(e, true);
            }

            @Override
            public void treeCollapsed(TreeExpansionEvent e) {
                remember(e, false);
            }

            private void remember(TreeExpansionEvent e, boolean open) {
                DefaultMutableTreeNode node = (DefaultMutableTreeNode) e.getPath().getLastPathComponent();
                Object o = node.getUserObject();
                if (o instanceof Group) {
                    Settings.setExpanded(((Group) o).key(), open);
                    if (open) { // JTree opens only the group: open its folders again as they were
                        SwingUtilities.invokeLater(() -> expandOpen(tree, node));
                    }
                } else if (o instanceof Folder) {
                    if (open) {
                        CLOSED.remove(closedKey(node));
                    } else {
                        CLOSED.add(closedKey(node));
                    }
                }
            }
        });
        tree.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (!SwingUtilities.isLeftMouseButton(e) || e.getClickCount() > 1) {
                    return; // the first click of a double click has opened it
                }
                ChangeRows.Action action = tree.actionAt(e.getPoint());
                Object o = userObjectAt(tree, e);
                if (action != null) {
                    perform(view, state, tree.nodeAt(e.getPoint()), action);
                } else if (o instanceof GitChanges.Entry) {
                    ScmOpen.diff(state.root, (GitChanges.Entry) o);
                }
            }

            @Override
            public void mousePressed(MouseEvent e) {
                popup(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                popup(e);
            }

            private void popup(MouseEvent e) {
                if (!e.isPopupTrigger()) {
                    return;
                }
                TreePath path = tree.getPathForLocation(e.getX(), e.getY());
                if (path == null) {
                    return;
                }
                tree.setSelectionPath(path);
                DefaultMutableTreeNode node = (DefaultMutableTreeNode) path.getLastPathComponent();
                JPopupMenu menu = node.getUserObject() instanceof GitChanges.Entry
                        ? fileMenu(view, state, (GitChanges.Entry) node.getUserObject(), groupOf(node).staged)
                        : groupMenu(view, state, groupOf(node), entriesBelow(node),
                                node.getUserObject() instanceof Folder ? "" : "All ");
                if (node.getUserObject() instanceof Folder) {
                    addIgnoreFolder(menu, view, state, ((Folder) node.getUserObject()).path, groupOf(node), entriesBelow(node));
                }
                menu.show(tree, e.getX(), e.getY());
            }
        });
        io.github.chris2011.netbeans.plugins.vscodelook.common.Spacing.tree(tree);
        JScrollPane scroll = new JScrollPane(tree);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        return scroll;
    }

    /** A click on an action of a row: for its file, or all files below it. */
    private static void perform(ScmView view, GitChanges.State state, DefaultMutableTreeNode node, ChangeRows.Action action) {
        List<GitChanges.Entry> entries = entriesBelow(node);
        switch (action) {
            case OPEN_FILE:
                ScmOpen.openFile(entries.get(0).file);
                break;
            case DISCARD:
                if (node.getUserObject() instanceof GitChanges.Entry) {
                    view.discard(state.root, entries.get(0));
                } else {
                    discard(view, state, entries);
                }
                break;
            case STAGE:
                stage(view, state, entries);
                break;
            default:
                unstage(view, state, entries);
        }
    }

    /** Expands {@code node} and every folder below it the user has not closed. */
    private static void expandOpen(JTree tree, DefaultMutableTreeNode node) {
        tree.expandPath(new TreePath(node.getPath()));
        for (int i = 0; i < node.getChildCount(); i++) {
            DefaultMutableTreeNode c = (DefaultMutableTreeNode) node.getChildAt(i);
            if (c.getUserObject() instanceof Folder && !CLOSED.contains(closedKey(c))) {
                expandOpen(tree, c);
            }
        }
    }

    private static Object userObjectAt(JTree tree, MouseEvent e) {
        TreePath path = tree.getPathForLocation(e.getX(), e.getY());
        return path == null ? null : ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
    }

    static JPopupMenu fileMenu(ScmView view, GitChanges.State state, GitChanges.Entry entry, boolean staged) {
        JPopupMenu menu = new JPopupMenu();
        menu.add(ScmView.item("Open File", () -> ScmOpen.openFile(entry.file)));
        menu.add(ScmView.item("Open Changes", () -> ScmOpen.diff(state.root, entry)));
        menu.addSeparator();
        if (staged) {
            menu.add(ScmView.item("Unstage Changes  −", () -> view.run(state.root, () -> GitChanges.unstage(state.root, List.of(entry.file)))));
        } else {
            menu.add(ScmView.item("Stage Changes  +", () -> view.run(state.root, () -> GitChanges.stage(state.root, List.of(entry.file)))));
            menu.add(ScmView.item("Discard Changes  ↶", () -> view.discard(state.root, entry)));
            if (entry.letter == 'U') { // Git goes on watching a tracked file, ignored or not
                menu.addSeparator();
                JMenu ignore = new JMenu("Add to .gitignore");
                for (String pattern : GitChanges.ignorePatterns(entry.path)) {
                    ignore.add(ScmView.item(pattern, () -> view.run(state.root, () -> GitChanges.ignore(state.root, pattern))));
                }
                menu.add(ignore);
            }
        }
        return menu;
    }

    /** For a folder with untracked files. */
    static void addIgnoreFolder(JPopupMenu menu, ScmView view, GitChanges.State state, String path, Group g,
            List<GitChanges.Entry> entries) {
        if (!g.staged && entries.stream().anyMatch(e -> e.letter == 'U')) {
            menu.addSeparator();
            menu.add(ScmView.item("Add to .gitignore",
                    () -> view.run(state.root, () -> GitChanges.ignore(state.root, GitChanges.ignoreFolder(path)))));
        }
    }

    /** A group ({@code all} "All ") or a folder (""): stage, unstage or discard all files below it. */
    private static JPopupMenu groupMenu(ScmView view, GitChanges.State state, Group g, List<GitChanges.Entry> entries,
            String all) {
        JPopupMenu menu = new JPopupMenu();
        if (g.staged) {
            menu.add(ScmView.item("Unstage " + all + "Changes  −", () -> unstage(view, state, entries)));
        } else {
            menu.add(ScmView.item("Stage " + all + "Changes  +", () -> stage(view, state, entries)));
            menu.add(ScmView.item("Discard " + all + "Changes  ↶", () -> discard(view, state, entries)));
        }
        return menu;
    }

    static void stage(ScmView view, GitChanges.State state, List<GitChanges.Entry> entries) {
        List<File> files = new ArrayList<>();
        entries.forEach(e -> files.add(e.file));
        view.run(state.root, () -> GitChanges.stage(state.root, files));
    }

    static void unstage(ScmView view, GitChanges.State state, List<GitChanges.Entry> entries) {
        List<File> files = new ArrayList<>();
        entries.forEach(e -> files.add(e.file));
        view.run(state.root, () -> GitChanges.unstage(state.root, files));
    }

    /** Discards after asking: cannot be undone. */
    static void discard(ScmView view, GitChanges.State state, List<GitChanges.Entry> entries) {
        if (entries.isEmpty()) {
            return;
        }
        NotifyDescriptor.Confirmation ask = new NotifyDescriptor.Confirmation("Discard " + entries.size()
                + (entries.size() == 1 ? " change" : " changes") + "? This cannot be undone.", "Discard Changes",
                NotifyDescriptor.OK_CANCEL_OPTION, NotifyDescriptor.WARNING_MESSAGE);
        if (DialogDisplayer.getDefault().notify(ask) == NotifyDescriptor.OK_OPTION) {
            view.run(state.root, () -> {
                for (GitChanges.Entry e : entries) {
                    GitChanges.discard(state.root, e);
                }
            });
        }
    }

    /** Icon and name; status, count and actions are at the right ({@link ChangeRows}). */
    private static final class Renderer implements TreeCellRenderer {
        private final StyledText cell = new StyledText();
        private final boolean treeMode;

        Renderer(boolean treeMode) {
            this.treeMode = treeMode;
            cell.setBorder(BorderFactory.createEmptyBorder(3, 2, 3, 8));
        }

        int rowHeight(JTree tree) {
            cell.setFont(tree.getFont());
            return cell.clear(FileIcons.folder(true)).getPreferredSize().height;
        }

        @Override
        public Component getTreeCellRendererComponent(JTree tree, Object value, boolean selected, boolean expanded,
                boolean leaf, int row, boolean focus) {
            Object o = ((DefaultMutableTreeNode) value).getUserObject();
            Color selFg = selected ? UIManager.getColor("Tree.selectionForeground") : null;
            cell.setFont(tree.getFont());
            cell.setForeground(selFg != null ? selFg : tree.getForeground());
            cell.until(((ChangeRows) tree).room(row));
            if (!(o instanceof GitChanges.Entry)) {
                return o instanceof Group ? cell.clear(null).add(((Group) o).title(), null, false)
                        : cell.clear(FileIcons.folder(expanded)).add(String.valueOf(o), null, false);
            }
            GitChanges.Entry e = (GitChanges.Entry) o;
            cell.clear(FileIcons.of(e.file)).add(name(e), null, false);
            if (!treeMode && e.path.contains("/")) { // in the tree the folders are nodes above the file
                cell.add("  " + e.path.substring(0, e.path.lastIndexOf('/')), SearchView.mutedColor(), false);
            }
            return cell;
        }
    }
}
