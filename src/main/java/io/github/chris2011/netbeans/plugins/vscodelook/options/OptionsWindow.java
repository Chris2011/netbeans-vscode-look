package io.github.chris2011.netbeans.plugins.vscodelook.options;

import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Image;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JScrollPane;
import javax.swing.JTree;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreeNode;
import javax.swing.tree.TreePath;
import org.netbeans.spi.options.OptionsPanelController;
import org.openide.DialogDescriptor;
import org.openide.DialogDisplayer;
import org.openide.filesystems.FileUtil;
import org.openide.util.ImageUtilities;
import org.openide.util.Lookup;
import org.openide.util.lookup.ProxyLookup;

/**
 * Options dialog for all of NetBeans (SPEC.md 2e.3b): categories and every page as a tree on the left (pages that
 * NetBeans shows as tabs are tree nodes of their own here), the selected page on the right. Controllers are created
 * when their page is first shown and share one master lookup, as in NetBeans' own dialog; OK and Apply save every
 * shown page, Cancel cancels them. "Classic Options" opens NetBeans' dialog.
 */
public final class OptionsWindow {

    private static final Logger LOG = Logger.getLogger(OptionsWindow.class.getName());

    final OptionsDialogPanel view = new OptionsDialogPanel();
    final List<AllOptions.Page> categories;
    private final List<AllOptions.Page> shown = new ArrayList<>();
    /** Path of the page on the right. */
    private String shownPath;
    private final Master master = new Master();
    private final JButton ok = new JButton("OK");
    private final JButton apply = new JButton("Apply");
    private final PropertyChangeListener changes = e -> updateButtons();
    /** What the search found on the shown page, marked over it. */
    private final PageMarks marks = new PageMarks();
    private javax.swing.JLayer<JComponent> marked;
    private String query = "";
    /** Typing settles before pages are opened for it (a page's controller is made when it is first shown). */
    private final javax.swing.Timer typing = new javax.swing.Timer(250, e -> filter(view.searchField.getText()));

    /** The lookup every controller gets: all created controllers' lookups. */
    private static final class Master extends ProxyLookup {
        private final List<Lookup> parts = new ArrayList<>();

        void add(Lookup l) {
            parts.add(l);
            setLookups(parts.toArray(new Lookup[0]));
        }
    }

    public OptionsWindow() {
        this(AllOptions.load(FileUtil.getConfigRoot()));
    }

    OptionsWindow(List<AllOptions.Page> categories) {
        this.categories = categories;
        view.setBorder(BorderFactory.createEmptyBorder(8, 8, 0, 8));
        view.setPreferredSize(new Dimension(1100, 720));
        view.searchField.putClientProperty("JTextField.placeholderText", "Search options");
        view.searchField.putClientProperty("JTextField.showClearButton", true);
        view.split.setDividerLocation(240);
        view.split.setBorder(BorderFactory.createEmptyBorder());
        view.titleLabel.setFont(view.titleLabel.getFont().deriveFont(Font.BOLD, view.titleLabel.getFont().getSize2D() + 4f));
        view.titleLabel.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 0));
        view.tree.setCellRenderer(new DefaultTreeCellRenderer() {
            @Override
            public Component getTreeCellRendererComponent(JTree t, Object value, boolean sel, boolean expanded,
                    boolean leaf, int row, boolean focus) {
                super.getTreeCellRendererComponent(t, value, sel, expanded, leaf, row, focus);
                Object o = ((DefaultMutableTreeNode) value).getUserObject();
                setIcon(o instanceof AllOptions.Page ? small(((AllOptions.Page) o).icon) : null);
                return this;
            }
        });
        view.tree.addTreeSelectionListener(e -> {
            Object o = ((DefaultMutableTreeNode) e.getPath().getLastPathComponent()).getUserObject();
            if (o instanceof AllOptions.Page) {
                show(((AllOptions.Page) o).first());
            }
        });
        typing.setRepeats(false);
        view.searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                typing.restart();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                typing.restart();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                typing.restart();
            }
        });
        filter("");
    }

    private static Icon small(Icon icon) {
        if (icon == null || icon.getIconHeight() == 20) {
            return icon;
        }
        Image img = ImageUtilities.icon2Image(icon).getScaledInstance(20, 20, Image.SCALE_SMOOTH);
        return new ImageIcon(img);
    }

    /**
     * Tree of the categories and pages matching {@code query} (a matching category keeps all its pages); the first page
     * that matches itself is shown, with what it shows of the query marked.
     */
    void filter(String query) {
        this.query = query;
        DefaultMutableTreeNode root = new DefaultMutableTreeNode("Options");
        for (AllOptions.Page c : categories) {
            DefaultMutableTreeNode cn = node(c, query, false);
            if (cn != null) {
                root.add(cn);
            }
        }
        view.tree.setModel(new DefaultTreeModel(root));
        if (!query.isBlank()) { // show where the matches are
            for (int i = 0; i < view.tree.getRowCount(); i++) {
                view.tree.expandRow(i);
            }
        }
        TreePath best = null;
        for (java.util.Enumeration<?> e = root.depthFirstEnumeration(); e.hasMoreElements() && !query.isBlank();) {
            DefaultMutableTreeNode n = (DefaultMutableTreeNode) e.nextElement();
            if (n.isLeaf() && n.getUserObject() instanceof AllOptions.Page && ((AllOptions.Page) n.getUserObject()).matches(query)) {
                best = new TreePath(n.getPath()); // the first page itself named so, rather than its category
                break;
            }
        }
        if (best == null && root.getChildCount() > 0) {
            TreeNode first = root.getChildAt(0);
            best = new TreePath(new Object[] {root, first});
        }
        if (best != null) {
            view.tree.setSelectionPath(best);
            view.tree.scrollPathToVisible(best);
            markShown();
        }
    }

    /** The page with those of its pages that match, all of them when it matches itself; null when nothing does. */
    private static DefaultMutableTreeNode node(AllOptions.Page page, String query, boolean all) {
        boolean matches = all || page.matches(query);
        DefaultMutableTreeNode n = new DefaultMutableTreeNode(page);
        for (AllOptions.Page p : page.pages) {
            DefaultMutableTreeNode child = node(p, query, matches);
            if (child != null) {
                n.add(child);
            }
        }
        return matches || n.getChildCount() > 0 ? n : null;
    }

    /** Marks the query on the shown page, once it has laid out (a page fills itself when it is first shown). */
    private void markShown() {
        javax.swing.SwingUtilities.invokeLater(() -> {
            AllOptions.Page page = AllOptions.find(categories, shownPath);
            if (marked != null && page != null && page.component != null) {
                marks.mark(page.component, query);
                marked.repaint();
            }
        });
    }

    /** Components marked on the shown page (tests, E2E). */
    List<JComponent> markedComponents() {
        return marks.marked();
    }

    /** E2E: searches as typed in the search field (without waiting for the typing to settle). */
    public void search(String text) {
        view.searchField.setText(text);
        typing.stop();
        filter(text);
    }

    /** E2E: texts of what is marked on the shown page. */
    public List<String> markedTexts() {
        List<String> out = new ArrayList<>();
        marks.marked().forEach(c -> out.add(String.valueOf(PageMarks.text(c)).trim()));
        return out;
    }

    /** Selects the page with this path ("Appearance/VSCodeLook", "Editor"). */
    public void select(String path) {
        AllOptions.Page page = AllOptions.find(categories, path);
        DefaultMutableTreeNode root = (DefaultMutableTreeNode) view.tree.getModel().getRoot();
        for (java.util.Enumeration<?> e = root.depthFirstEnumeration(); e.hasMoreElements();) {
            DefaultMutableTreeNode n = (DefaultMutableTreeNode) e.nextElement();
            if (n.getUserObject() == page) {
                TreePath tp = new TreePath(n.getPath());
                view.tree.setSelectionPath(tp);
                view.tree.scrollPathToVisible(tp);
                return;
            }
        }
    }

    /**
     * Creates the page's controller on first use, then shows its panel on the right. In the order of NetBeans' own
     * dialog, which the pages rely on: component, listener, component in the dialog, and only then {@code update()}
     * (most pages fill the panel there; before {@code getComponent} they have none).
     */
    void show(AllOptions.Page page) {
        boolean first = page.controller == null;
        if (first) {
            try {
                page.controller = page.factory.get();
                Lookup l = page.controller.getLookup();
                if (l != null) {
                    master.add(l);
                }
                page.component = page.controller.getComponent(master);
                page.controller.addPropertyChangeListener(changes);
            } catch (RuntimeException | LinkageError ex) {
                failed(page, ex);
                first = false;
            }
        }
        shownPath = page.path;
        view.titleLabel.setText(page.title);
        view.pageHolder.removeAll();
        JScrollPane scroll = new JScrollPane(page.component);
        scroll.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 0));
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        marks.clear();
        marked = new javax.swing.JLayer<>(scroll, marks);
        view.pageHolder.add(marked);
        if (first) {
            try {
                page.controller.update();
                shown.add(page);
            } catch (RuntimeException | LinkageError ex) {
                failed(page, ex);
                scroll.setViewportView(page.component);
            }
        }
        view.pageHolder.revalidate();
        view.pageHolder.repaint();
        updateButtons();
        markShown();
    }

    /** A broken page shows why; the next click tries again. */
    private static void failed(AllOptions.Page page, Throwable ex) {
        LOG.log(Level.WARNING, "Options page " + page.path, ex);
        page.controller = null;
        page.component = new javax.swing.JLabel("  This page could not be opened: " + ex);
    }

    /** A page is being asked for its state: some tell a change when they are asked, which must not ask them again. */
    private boolean asking;

    /** OK and Apply need every shown page to be valid; Apply also something changed. */
    private void updateButtons() {
        if (asking) {
            return;
        }
        asking = true;
        try {
            boolean valid = shown.stream().allMatch(p -> p.controller.isValid());
            ok.setEnabled(valid);
            apply.setEnabled(valid && shown.stream().anyMatch(p -> p.controller.isChanged()));
        } finally {
            asking = false;
        }
    }

    public void applyAll() {
        for (AllOptions.Page p : shown) {
            p.controller.applyChanges();
            applied.add(p);
        }
        updateButtons();
    }

    /** Pages saved with Apply or canceled: nothing to undo any more, and Formatting fails when asked to. */
    private final java.util.Set<AllOptions.Page> applied = new java.util.HashSet<>();

    public void cancelAll() {
        for (AllOptions.Page p : shown) {
            try {
                if (!applied.contains(p) || p.controller.isChanged()) {
                    applied.add(p); // once
                    p.controller.cancel();
                }
            } catch (RuntimeException ex) { // the other pages still get their cancel
                LOG.log(Level.INFO, "Options page " + p.path, ex);
            }
        }
    }

    /** All categories with their pages (E2E). */
    public List<AllOptions.Page> categories() {
        return categories;
    }

    /** Path of the page shown now (E2E). */
    public String shownPath() {
        return shownPath;
    }

    /** The page with this path has been shown (its controller exists). */
    public boolean isShown(String path) {
        return shown.stream().anyMatch(p -> p.path.equals(path));
    }

    /** The dialog's content (E2E: shown in a plain window). */
    public javax.swing.JComponent component() {
        return view;
    }

    /** The category tree (E2E). */
    public javax.swing.JTree tree() {
        return view.tree;
    }

    /** Pages whose controller exists (tests, E2E). */
    List<AllOptions.Page> shownPages() {
        return shown;
    }

    /** Opens the dialog, optionally at a page ("Appearance/VSCodeLook"). */
    public static void open(String path) {
        OptionsWindow w = new OptionsWindow();
        if (path != null) {
            w.select(path);
        }
        w.createDialog(true).setVisible(true);
    }

    /** NetBeans' own options dialog. */
    public static void openClassic() {
        OptionsRedirect.openClassic(null);
    }

    /** The dialog, not shown yet: OK and Apply save, any other way out cancels; closing disposes it. */
    public Dialog createDialog(boolean modal) {
        JButton cancel = new JButton("Cancel");
        JButton classic = new JButton("Classic Options\u2026");
        classic.setToolTipText("NetBeans' own options dialog");
        Dialog[] dialog = new Dialog[1];
        boolean[] saved = new boolean[1];
        DialogDescriptor d = new DialogDescriptor(view, "Options", modal, new Object[] {ok, apply, cancel}, ok,
                DialogDescriptor.DEFAULT_ALIGN, null, e -> {
                    if (e.getSource() == ok || e.getSource() == apply) {
                        applyAll();
                        saved[0] = e.getSource() == ok;
                    }
                    if (e.getSource() == ok || e.getSource() == cancel || e.getSource() == classic) {
                        dialog[0].dispose();
                    }
                    if (e.getSource() == classic) { // after this dialog is gone: NetBeans allows one at a time
                        String path = shownPath;
                        javax.swing.SwingUtilities.invokeLater(() -> OptionsRedirect.openClassic(path));
                    }
                });
        d.setClosingOptions(new Object[] {ok, cancel, classic});
        d.setAdditionalOptions(new Object[] {classic});
        dialog[0] = DialogDisplayer.getDefault().createDialog(d);
        dialog[0].addWindowListener(new java.awt.event.WindowAdapter() {
            private boolean done;

            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                dialog[0].dispose();
            }

            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
                if (!done) {
                    done = true;
                    if (!saved[0]) {
                        cancelAll();
                    }
                }
            }
        });
        return dialog[0];
    }
}
