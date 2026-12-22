package io.github.chris2011.netbeans.plugins.vscodelook.navigator;

import io.github.chris2011.netbeans.plugins.vscodelook.structure.StructureNodes;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import org.netbeans.spi.navigator.NavigatorPanel;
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
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/**
 * NetBeans' Navigator in a window of its own, with a field that filters while typing (SPEC.md 2z). It shows the very
 * nodes of the panels NetBeans has for the kind of file (icons, texts, order and menus are the same), and follows the editor
 * in use. The panels exist once, so they stay where they are: only their nodes are shown here, as copies. Kinds of files
 * without a panel that has nodes show our own symbols. All on the EDT.
 */
public final class NavigatorWindow extends JDialog {

    private static NavigatorWindow shown;
    /** Where it was last, until the IDE ends. */
    private static Rectangle place;

    private final JTextField filter = new JTextField();
    private final JComboBox<String> choice = new JComboBox<>();
    private final Tree tree = new Tree();
    private final JLabel none = new JLabel("", JLabel.CENTER);
    private final JPanel center = new JPanel(new BorderLayout());
    private List<NavigatorPanel> panels = List.of();
    private DataObject file;
    /** The panel whose nodes are shown, null: our symbols, or none. */
    private NavigatorPanel panel;
    /** We told the panel its file, as NetBeans' window does; the panel keeps it weakly. */
    private Lookup told;
    private ExplorerManager source;
    private boolean filling;

    private final PropertyChangeListener root = e -> {
        if (ExplorerManager.PROP_ROOT_CONTEXT.equals(e.getPropertyName())) {
            SwingUtilities.invokeLater(this::fill);
        }
    };
    private final PropertyChangeListener windows = e -> {
        if (TopComponent.Registry.PROP_ACTIVATED.equals(e.getPropertyName()) || TopComponent.Registry.PROP_TC_CLOSED.equals(e.getPropertyName())) {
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

    private NavigatorWindow(Window owner) {
        super(owner, "Navigator", ModalityType.MODELESS);
        setName("navigator.window");
        filter.setName("navigator.filter");
        filter.putClientProperty("JTextField.placeholderText", "Search");
        filter.putClientProperty("JTextField.showClearButton", true);
        filter.getAccessibleContext().setAccessibleName("Search in the Navigator");
        choice.getAccessibleContext().setAccessibleName("Navigator panel");
        JPanel top = new JPanel(new BorderLayout(0, Zoom.scale(4)));
        top.setBorder(BorderFactory.createEmptyBorder(Zoom.scale(6), Zoom.scale(6), Zoom.scale(6), Zoom.scale(6)));
        top.add(filter, BorderLayout.NORTH);
        top.add(choice, BorderLayout.SOUTH);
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
        getRootPane().registerKeyboardAction(e -> {
            if (filter.getText().isEmpty()) {
                dispose();
            } else {
                filter.setText("");
            }
        }, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(Zoom.scale(220), Zoom.scale(200)));
        TopComponent.getRegistry().addPropertyChangeListener(windows);
    }

    /** Opens the window over the one in use, or brings it to the front. */
    public static NavigatorWindow open(Window owner) {
        if (shown != null && shown.getOwner() != owner) {
            shown.dispose();
        }
        if (shown == null) {
            shown = new NavigatorWindow(owner);
            Dimension d = new Dimension(Zoom.scale(340), Math.max(Zoom.scale(300), owner.getHeight() * 2 / 3));
            Rectangle r = place != null ? place : new Rectangle(owner.getX() + owner.getWidth() - d.width - Zoom.scale(140),
                    owner.getY() + Zoom.scale(110), d.width, d.height);
            shown.setBounds(r);
            shown.follow();
            shown.setVisible(true);
        }
        shown.toFront();
        shown.filter.requestFocusInWindow();
        shown.filter.selectAll();
        return shown;
    }

    public static void uninstall() {
        if (shown != null) {
            shown.dispose();
        }
    }

    @Override
    public void dispose() {
        if (shown == this) {
            place = getBounds();
            shown = null;
            TopComponent.getRegistry().removePropertyChangeListener(windows);
            leave();
        }
        super.dispose();
    }

    // ---- the file in use -----------------------------------------------------------------------------------

    /** Shows the file of the editor in use; stays with the last one while another window is in use. */
    private void follow() {
        if (shown != this) {
            return;
        }
        TopComponent tc = TopComponent.getRegistry().getActivated();
        if (tc == null || !WindowManager.getDefault().isOpenedEditorTopComponent(tc)) {
            javax.swing.text.JTextComponent editor = org.netbeans.api.editor.EditorRegistry.lastFocusedComponent();
            tc = editor == null ? null : (TopComponent) SwingUtilities.getAncestorOfClass(TopComponent.class, editor);
        }
        DataObject now = tc == null || !tc.isOpened() ? null : tc.getLookup().lookup(DataObject.class);
        if (now != null && now.equals(file)) {
            if (panel != null && !panel.getComponent().isShowing() && told == null) { // NetBeans' window had it and was closed
                use(panel);
            }
            return;
        }
        file = now;
        panels = now == null ? List.of() : panels(now.getPrimaryFile());
        filling = true;
        choice.setModel(new DefaultComboBoxModel<>(panels.stream().map(NavigatorPanel::getDisplayName).toArray(String[]::new)));
        choice.setVisible(panels.size() > 1);
        filling = false;
        setTitle(now == null ? "Navigator" : now.getPrimaryFile().getNameExt() + " - Navigator");
        use(panels.isEmpty() ? null : panels.get(0));
    }

    /** NetBeans' panels for a file, as its own window finds them. */
    static List<NavigatorPanel> panels(FileObject f) {
        Set<NavigatorPanel> out = new LinkedHashSet<>(Lookups.forPath("Navigator/Panels/" + f.getMIMEType()).lookupAll(NavigatorPanel.class));
        for (NavigatorPanel.DynamicRegistration r : Lookup.getDefault().lookupAll(NavigatorPanel.DynamicRegistration.class)) {
            out.addAll(r.panelsFor(f.toURI()));
        }
        return new ArrayList<>(out);
    }

    private void leave() {
        if (source != null) {
            source.removePropertyChangeListener(root);
        }
        if (panel != null && told != null && !panel.getComponent().isShowing()) {
            panel.panelDeactivated();
        }
        source = null;
        panel = null;
        told = null;
    }

    private void use(NavigatorPanel next) {
        leave();
        panel = next;
        ExplorerManager.Provider p = next == null ? null : find(next.getComponent(), ExplorerManager.Provider.class);
        if (p != null) {
            source = p.getExplorerManager();
            source.addPropertyChangeListener(root);
            if (!next.getComponent().isShowing()) { // else NetBeans' window did
                if (next instanceof org.netbeans.spi.navigator.NavigatorPanelWithToolbar) {
                    // as NetBeans' window does first: the panel for Java uses its toolbar without having made it
                    ((org.netbeans.spi.navigator.NavigatorPanelWithToolbar) next).getToolbarComponent();
                }
                told = Lookups.fixed(file.getPrimaryFile(), file);
                next.panelActivated(told);
            }
        }
        fill();
    }

    // ---- the nodes -----------------------------------------------------------------------------------------

    private void fill() {
        if (shown != this) {
            return;
        }
        String text = filter.getText().trim();
        Node from = source != null ? source.getRootContext() : file == null ? null : StructureNodes.symbols(file.getPrimaryFile());
        center.removeAll();
        if (from == null) {
            tree.manager.setRootContext(new AbstractNode(Children.LEAF));
            none.setText(file == null ? "No file is open" : "Nothing to show for this file");
            center.add(none);
        } else {
            JTree theirs = panel == null || source == null ? null : find(panel.getComponent(), JTree.class);
            tree.view.setRootVisible(theirs != null && theirs.isRootVisible());
            center.add(tree);
            tree.manager.setRootContext(new FilteredNode(from, text));
            if (text.isEmpty()) {
                for (Node n : tree.manager.getRootContext().getChildren().getNodes()) {
                    tree.view.expandNode(n);
                }
            } else {
                tree.view.expandAll();
                Node first = FilteredNode.first(tree.manager.getRootContext(), text);
                select(first);
            }
        }
        center.revalidate();
        center.repaint();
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

    // ---- E2E -----------------------------------------------------------------------------------------------

    /** Types a text; the rows shown then, HTML names as they are painted. */
    public String probe(String text) {
        if (text != null) {
            filter.setText(text);
        }
        StringBuilder out = new StringBuilder();
        rows(tree.manager.getRootContext(), out);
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
}
