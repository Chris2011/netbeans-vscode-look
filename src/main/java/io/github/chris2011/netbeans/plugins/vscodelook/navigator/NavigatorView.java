package io.github.chris2011.netbeans.plugins.vscodelook.navigator;

import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.structure.StructureNodes;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.ActionEvent;
import java.awt.event.HierarchyEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import org.netbeans.spi.navigator.NavigatorLookupHint;
import org.netbeans.spi.navigator.NavigatorPanel;
import org.netbeans.spi.navigator.NavigatorPanelWithToolbar;
import org.openide.explorer.ExplorerManager;
import org.openide.explorer.view.BeanTreeView;
import org.openide.filesystems.FileObject;
import org.openide.loaders.DataObject;
import org.openide.nodes.AbstractNode;
import org.openide.nodes.Children;
import org.openide.nodes.Node;
import org.openide.util.ContextAwareAction;
import org.openide.util.Lookup;
import org.openide.util.lookup.Lookups;
import org.openide.util.lookup.ProxyLookup;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/**
 * NetBeans' Navigator as content of a section of the side bar, or of the list "Go to Symbol in Editor" ({@link GoToSymbol}),
 * with a field that filters while typing (SPEC.md 2z). NetBeans' panels for the kind of file exist once in the IDE. The
 * section of the main window shows the panel itself, with its buttons; while a text is in the field, in project windows and
 * in the list it is a tree of the same nodes (icons, texts, order and menus are the same). Kinds of files without a panel
 * show our own symbols. All on the EDT.
 */
public final class NavigatorView extends JPanel {

    /** Who told a panel its file last: another view with the same file needs not do it again. */
    private static final Map<NavigatorPanel, NavigatorView> TOLD = new WeakHashMap<>();
    /** Panels that were shown: they need the look and feel when it changes, though they are in no window. */
    private static final Map<Component, Boolean> SEEN = new WeakHashMap<>();

    final JTextField filter = new JTextField();
    private final JComboBox<String> choice = new JComboBox<>();
    private final Tree tree = new Tree();
    private final JLabel none = new JLabel("", JLabel.CENTER);
    private final JPanel center = new JPanel(new BorderLayout());
    private final JPanel tools = new JPanel(new BorderLayout());
    /** The window whose files are shown; null: the one file of the list "Go to Symbol". */
    private final ProjectScope scope;
    /** Told after the way to a symbol. */
    private final Runnable opened;
    private List<NavigatorPanel> panels = List.of();
    private DataObject file;
    /** What the window in use wants to be shown instead of its file (the designer: the components of the form). */
    private NavigatorLookupHint hint;
    private Lookup hintOf;
    /** The panel shown, null: our symbols, or none. */
    private NavigatorPanel panel;
    /** We told the panel its file, as NetBeans' window does; the panel keeps it weakly. */
    private Lookup told;
    private ExplorerManager source;
    private boolean filling;
    private boolean active;

    private final PropertyChangeListener root = e -> {
        if (ExplorerManager.PROP_ROOT_CONTEXT.equals(e.getPropertyName())) {
            SwingUtilities.invokeLater(this::fill);
        }
    };
    private final PropertyChangeListener windows = e -> {
        if (!TopComponent.Registry.PROP_OPENED.equals(e.getPropertyName())) {
            SwingUtilities.invokeLater(this::follow);
        }
    };

    /** The nodes: a view finds its manager in a component above it. */
    private static final class Tree extends JPanel implements ExplorerManager.Provider {
        final ExplorerManager manager = new ExplorerManager();
        final BeanTreeView view = new BeanTreeView();

        Tree() {
            super(new BorderLayout());
            view.setBorder(BorderFactory.createEmptyBorder());
            add(view);
        }

        @Override
        public ExplorerManager getExplorerManager() {
            return manager;
        }
    }

    /** The section of a window: follows what is in use there while it is shown. */
    public NavigatorView(ProjectScope scope) {
        this(scope, () -> { });
        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing() != active) {
                active = isShowing();
                if (active) {
                    TopComponent.getRegistry().addPropertyChangeListener(windows);
                    SwingUtilities.invokeLater(this::follow); // the panels ask for the selection, which is not there yet
                } else {
                    TopComponent.getRegistry().removePropertyChangeListener(windows);
                    leave();
                    file = null;
                    hint = null;
                }
            }
        });
    }

    /** The symbols of one file, to go to one of them. */
    NavigatorView(DataObject file, Runnable opened) {
        this((ProjectScope) null, opened);
        tree.view.setPopupAllowed(false);
        tree.view.setDefaultActionAllowed(false);
        JTree t = find(tree.view, JTree.class);
        t.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                java.awt.Rectangle row = t.getRowForLocation(e.getX(), e.getY()) < 0 ? null
                        : t.getPathBounds(t.getPathForLocation(e.getX(), e.getY()));
                if (SwingUtilities.isLeftMouseButton(e) && row != null && row.contains(e.getPoint())) { // not the arrow before it
                    open();
                }
            }
        });
        active = true;
        show(file, null, null);
    }

    private NavigatorView(ProjectScope scope, Runnable opened) {
        super(new BorderLayout());
        this.scope = scope;
        this.opened = opened;
        filter.setName("navigator.filter");
        filter.putClientProperty("JTextField.placeholderText", scope == null ? "Go to Symbol in Editor" : "Search");
        filter.putClientProperty("JTextField.showClearButton", scope != null);
        filter.getAccessibleContext().setAccessibleName(scope == null ? "Go to Symbol in Editor" : "Search in the Navigator");
        choice.getAccessibleContext().setAccessibleName("Navigator panel");
        choice.setVisible(false);
        tools.setVisible(false);
        JPanel top = new JPanel(new BorderLayout(0, Zoom.scale(4)));
        int gap = scope == null ? 0 : Zoom.scale(6);
        top.setBorder(BorderFactory.createEmptyBorder(gap, gap, Zoom.scale(4), gap));
        top.add(filter, BorderLayout.NORTH);
        if (scope != null) {
            top.add(choice);
            top.add(tools, BorderLayout.SOUTH);
        }
        add(top, BorderLayout.NORTH);
        add(center);
        choice.addActionListener(e -> {
            if (!filling && choice.getSelectedIndex() >= 0) {
                use(panels.get(choice.getSelectedIndex()));
            }
        });
        filter.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                fill();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                fill();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
            }
        });
        filter.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                JTree t = find(tree.view, JTree.class);
                int page = Math.max(1, t.getVisibleRect().height / Math.max(1, t.getRowHeight() > 0 ? t.getRowHeight() : 20) - 1);
                switch (e.getKeyCode()) {
                    case KeyEvent.VK_DOWN -> move(t, 1);
                    case KeyEvent.VK_UP -> move(t, -1);
                    case KeyEvent.VK_PAGE_DOWN -> move(t, page);
                    case KeyEvent.VK_PAGE_UP -> move(t, -page);
                    case KeyEvent.VK_ENTER -> open();
                    default -> {
                        return;
                    }
                }
                e.consume();
            }
        });
    }

    /** The panels in no window now; their colors change with the theme all the same. */
    public static List<Component> hidden() {
        List<Component> out = new ArrayList<>(SEEN.keySet());
        out.removeIf(c -> SwingUtilities.getWindowAncestor(c) != null);
        return out;
    }

    // ---- the file in use -----------------------------------------------------------------------------------

    private static boolean isEditor(TopComponent tc) {
        return tc != null && tc.isOpened() && WindowManager.getDefault().isOpenedEditorTopComponent(tc);
    }

    /** The file of the editor in use, or the one selected in a tree; else it stays with the last one. */
    private void follow() {
        if (!active) {
            return;
        }
        TopComponent tc = TopComponent.getRegistry().getActivated();
        if (tc != null && ProjectScope.of(tc) == scope && !isEditor(tc)) {
            Node[] nodes = TopComponent.getRegistry().getActivatedNodes();
            DataObject selected = nodes.length == 1 ? nodes[0].getLookup().lookup(DataObject.class) : null;
            if (selected != null && selected.getPrimaryFile().isData()) {
                show(selected, null, null);
                return;
            }
        }
        if (!isEditor(tc) || ProjectScope.of(tc) != scope) {
            if (file != null && file.isValid()) {
                show(file, hint, hintOf);
                return;
            }
            tc = null;
            for (javax.swing.text.JTextComponent editor : org.netbeans.api.editor.EditorRegistry.componentList()) { // last used first
                TopComponent of = (TopComponent) SwingUtilities.getAncestorOfClass(TopComponent.class, editor);
                if (tc == null && isEditor(of) && ProjectScope.of(of) == scope) {
                    tc = of;
                }
            }
        }
        Lookup in = tc == null ? null : tc.getLookup();
        show(in == null ? null : in.lookup(DataObject.class), in == null ? null : in.lookup(NavigatorLookupHint.class), in);
    }

    private void show(DataObject now, NavigatorLookupHint wanted, Lookup of) {
        boolean same = java.util.Objects.equals(now, file) && type(wanted).equals(type(hint));
        NavigatorView teller = panel == null ? null : TOLD.get(panel);
        if (same && now != null && (panel == null || teller != null && java.util.Objects.equals(teller.file, file))) {
            return; // else another view told the panel its file
        }
        NavigatorPanel before = panel;
        file = now;
        hint = wanted;
        hintOf = of;
        panels = now == null ? List.of() : panels(now.getPrimaryFile(), wanted);
        filling = true;
        choice.setModel(new DefaultComboBoxModel<>(panels.stream().map(NavigatorPanel::getDisplayName).toArray(String[]::new)));
        choice.setVisible(panels.size() > 1);
        int at = before == null ? 0 : Math.max(0, panels.indexOf(before)); // the same kind of file: the panel chosen there
        if (!panels.isEmpty()) {
            choice.setSelectedIndex(at);
        }
        filling = false;
        use(panels.isEmpty() ? null : panels.get(at));
    }

    private static String type(NavigatorLookupHint h) {
        return h == null ? "" : h.getContentType();
    }

    /** NetBeans' panels for a file, as its own window finds them. */
    static List<NavigatorPanel> panels(FileObject f, NavigatorLookupHint hint) {
        Set<NavigatorPanel> out = new LinkedHashSet<>();
        if (hint != null) {
            out.addAll(Lookups.forPath("Navigator/Panels/" + hint.getContentType()).lookupAll(NavigatorPanel.class));
        }
        Collection<? extends NavigatorPanel> own = Lookups.forPath("Navigator/Panels/" + f.getMIMEType()).lookupAll(NavigatorPanel.class);
        out.addAll(own);
        for (NavigatorPanel.DynamicRegistration r : Lookup.getDefault().lookupAll(NavigatorPanel.DynamicRegistration.class)) {
            out.addAll(r.panelsFor(f.toURI()));
        }
        return new ArrayList<>(out);
    }

    /** Stops with the panel. */
    void leave() {
        if (source != null) {
            source.removePropertyChangeListener(root);
        }
        if (panel != null && TOLD.get(panel) == this) {
            TOLD.remove(panel);
            panel.panelDeactivated();
        }
        source = null;
        panel = null;
        told = null;
    }

    private void use(NavigatorPanel next) {
        leave();
        panel = next;
        if (next != null) {
            Component c = next.getComponent();
            SEEN.put(c, true);
            ExplorerManager.Provider p = find(c, ExplorerManager.Provider.class);
            if (p != null) {
                source = p.getExplorerManager();
                source.addPropertyChangeListener(root);
            }
            NavigatorView other = TOLD.get(next);
            if (other == null || !java.util.Objects.equals(other.file, file)) {
                if (next instanceof NavigatorPanelWithToolbar) {
                    // as NetBeans' window does first: the panel for Java uses its toolbar without having made it
                    ((NavigatorPanelWithToolbar) next).getToolbarComponent();
                }
                if (other != null) {
                    next.panelDeactivated();
                }
                Lookup own = Lookups.fixed(file.getPrimaryFile(), file);
                told = hint == null ? own : new ProxyLookup(own, hintOf);
                TOLD.put(next, this);
                next.panelActivated(told);
            }
        }
        fill();
    }

    // ---- the nodes -----------------------------------------------------------------------------------------

    private void fill() {
        if (!active) {
            return;
        }
        boolean whole = scope == ProjectScope.MAIN && panel != null; // NetBeans' panel itself, not a copy of its nodes
        filter.setVisible(!whole || source != null);
        String text = filter.isVisible() ? filter.getText().trim() : "";
        JComponent bar = whole && panel instanceof NavigatorPanelWithToolbar ? ((NavigatorPanelWithToolbar) panel).getToolbarComponent() : null;
        tools.removeAll();
        tools.setVisible(bar != null);
        if (bar != null) {
            tools.add(bar);
        }
        Component before = center.getComponentCount() == 0 ? null : center.getComponent(0);
        Component now;
        if (whole && text.isEmpty()) {
            now = panel.getComponent();
        } else {
            now = nodes(text);
        }
        if (now != before) {
            center.removeAll();
            center.add(now);
            center.revalidate();
        }
        center.repaint();
    }

    private Component nodes(String text) {
        Node from = source != null ? source.getRootContext() : file == null ? null : StructureNodes.symbols(file.getPrimaryFile());
        if (from == null) {
            tree.manager.setRootContext(new AbstractNode(Children.LEAF));
            none.setText(file == null ? "No file is open" : "Nothing to show for this file");
            return none;
        }
        JTree theirs = panel == null || source == null ? null : find(panel.getComponent(), JTree.class);
        tree.view.setRootVisible(theirs != null && theirs.isRootVisible());
        tree.manager.setRootContext(new FilteredNode(from, text));
        if (text.isEmpty()) {
            for (Node n : tree.manager.getRootContext().getChildren().getNodes()) {
                tree.view.expandNode(n);
            }
        } else {
            tree.view.expandAll();
            select(FilteredNode.first(tree.manager.getRootContext(), text));
        }
        return tree;
    }

    private void select(Node n) {
        try {
            tree.manager.setSelectedNodes(n == null ? new Node[0] : new Node[] {n});
        } catch (java.beans.PropertyVetoException ex) {
            // stays as it is
        }
    }

    private static void move(JTree t, int by) {
        if (t.getRowCount() > 0) {
            int row = t.getLeadSelectionRow() < 0 ? (by > 0 ? 0 : t.getRowCount() - 1)
                    : Math.max(0, Math.min(t.getRowCount() - 1, t.getLeadSelectionRow() + by));
            t.setSelectionRow(row);
            t.scrollRowToVisible(row);
        }
    }

    /** As a double click: to the place in the file. */
    private void open() {
        for (Node n : tree.manager.getSelectedNodes()) {
            Action a = n.getPreferredAction();
            a = a instanceof ContextAwareAction ? ((ContextAwareAction) a).createContextAwareInstance(n.getLookup()) : a;
            if (a != null && a.isEnabled()) {
                a.actionPerformed(new ActionEvent(n, ActionEvent.ACTION_PERFORMED, ""));
                opened.run(); // after it: the panel forgets its nodes when the list closes
                return;
            }
        }
    }

    private static <T> T find(Component c, Class<T> type) {
        if (type.isInstance(c)) {
            return type.cast(c);
        }
        if (c instanceof Container) {
            for (Component child : ((Container) c).getComponents()) {
                T t = find(child, type);
                if (t != null) {
                    return t;
                }
            }
        }
        return null;
    }

    public void focusFilter() {
        filter.requestFocusInWindow();
    }

    // ---- E2E -----------------------------------------------------------------------------------------------

    /** Types a text; the rows shown then, HTML names as they are painted. */
    public String probe(String text) {
        if (text != null) {
            filter.setText(text);
        }
        StringBuilder out = new StringBuilder();
        Component now = center.getComponentCount() == 0 ? null : center.getComponent(0);
        rows(now == tree || source == null ? tree.manager.getRootContext() : source.getRootContext(), out);
        return out.toString();
    }

    private static void rows(Node n, StringBuilder out) {
        for (Node c : n.getChildren().getNodes(true)) {
            out.append(c.getHtmlDisplayName() == null ? c.getDisplayName() : c.getHtmlDisplayName()).append('\n');
            rows(c, out);
        }
    }

    /** Presses a key in the field. */
    public void press(int key) {
        filter.dispatchEvent(new KeyEvent(filter, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, key, KeyEvent.CHAR_UNDEFINED));
    }

    /** The rows of NetBeans' own panel for the same file. */
    public String original() {
        StringBuilder out = new StringBuilder();
        if (source != null) {
            rows(source.getRootContext(), out);
        }
        return out.toString();
    }

    /** The file shown, and whether NetBeans' panel itself is. */
    public String state() {
        return (file == null ? "none" : file.getPrimaryFile().getNameExt()) + (panel != null && panel.getComponent().getParent() == center ? " panel" : "");
    }
}
