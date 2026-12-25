package io.github.chris2011.netbeans.plugins.vscodelook.sidebar;

import java.awt.BorderLayout;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import javax.swing.ActionMap;
import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.text.DefaultEditorKit;
import org.openide.actions.FindAction;
import org.openide.explorer.ExplorerManager;
import org.openide.explorer.ExplorerUtils;
import org.openide.explorer.view.BeanTreeView;
import org.openide.nodes.Node;
import org.openide.util.Lookup;
import org.openide.util.Utilities;
import org.openide.util.actions.SystemAction;

/**
 * A node tree with its own ExplorerManager (BeanTreeView finds the manager through this provider), set up like
 * NetBeans' Projects window: the tree is the context of its own menus ({@link Lookup.Provider} with the selected
 * nodes, so a right click works at once, not only after the focus has moved here) and has copy, cut, paste and
 * delete. The selection of the focused tree also becomes the activated nodes of the window around it, for the main
 * menu and shortcuts.
 */
public final class NodeTree extends JPanel implements ExplorerManager.Provider, Lookup.Provider {

    private final ExplorerManager manager = new ExplorerManager();
    final BeanTreeView view = new BeanTreeView();
    private final Lookup lookup;

    public NodeTree(Node root) {
        super(new BorderLayout());
        manager.setRootContext(root);
        view.setRootVisible(false);
        view.setBorder(BorderFactory.createEmptyBorder());
        if (view.getViewport().getView() instanceof javax.swing.JTree) {
            io.github.chris2011.netbeans.plugins.vscodelook.common.Spacing.tree((javax.swing.JTree) view.getViewport().getView());
        }
        add(view, BorderLayout.CENTER);
        ActionMap map = getActionMap();
        map.put(DefaultEditorKit.copyAction, ExplorerUtils.actionCopy(manager));
        map.put(DefaultEditorKit.cutAction, ExplorerUtils.actionCut(manager));
        map.put(DefaultEditorKit.pasteAction, ExplorerUtils.actionPaste(manager));
        map.put("delete", io.github.chris2011.netbeans.plugins.vscodelook.explorer.UndoDelete.wrap( // undo from a notification
                ExplorerUtils.actionDelete(manager, true), manager::getSelectedNodes));
        map.put(SystemAction.get(FindAction.class).getActionMapKey(),
                new io.github.chris2011.netbeans.plugins.vscodelook.search.FindInSelection(this, manager::getSelectedNodes));
        lookup = ExplorerUtils.createLookup(manager, map);
        manager.addPropertyChangeListener(e -> {
            if (ExplorerManager.PROP_SELECTED_NODES.equals(e.getPropertyName()) && hasFocusInside()) {
                activate();
            }
        });
        // the tree itself has the focus, not the scroll pane; a click selects before the focus comes
        view.getViewport().getView().addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                if (manager.getSelectedNodes().length > 0) {
                    activate();
                }
            }
        });
    }

    private java.beans.PropertyChangeListener sourceRoot; // held here: the source knows it weakly

    /** Shows the nodes of another explorer, also when it gets its root (again) later. */
    public void follow(ExplorerManager source) {
        sourceRoot = e -> {
            if (ExplorerManager.PROP_ROOT_CONTEXT.equals(e.getPropertyName())) {
                javax.swing.SwingUtilities.invokeLater(() -> manager.setRootContext(
                        io.github.chris2011.netbeans.plugins.vscodelook.explorer.ExplorerViews.opening(source.getRootContext())));
            }
        };
        source.addPropertyChangeListener(org.openide.util.WeakListeners.propertyChange(sourceRoot, source));
        sourceRoot.propertyChange(new java.beans.PropertyChangeEvent(source, ExplorerManager.PROP_ROOT_CONTEXT, null, null));
    }

    @Override
    public void addNotify() {
        super.addNotify();
        ExplorerUtils.activateActions(manager, true);
    }

    @Override
    public void removeNotify() {
        ExplorerUtils.activateActions(manager, false);
        super.removeNotify();
    }

    /** The selected nodes and this tree's copy/cut/paste/delete: the context of its menus. */
    @Override
    public Lookup getLookup() {
        return lookup;
    }

    /** The selection becomes the activated nodes of the window around the tree (side bar, project window, ...). */
    private void activate() {
        org.openide.windows.TopComponent tc = (org.openide.windows.TopComponent)
                javax.swing.SwingUtilities.getAncestorOfClass(org.openide.windows.TopComponent.class, this);
        if (tc != null) {
            tc.setActivatedNodes(manager.getSelectedNodes());
        } else {
            io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityHost host =
                    io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope.of(this).host();
            if (host != null) {
                host.select(manager.getSelectedNodes());
            } else {
                SideBar.activate(manager.getSelectedNodes());
            }
        }
    }

    /** In a project window Build, Run, ... take the project selected here, not the one of the open file. */
    @Override
    protected boolean processKeyBinding(javax.swing.KeyStroke key, java.awt.event.KeyEvent e, int condition, boolean pressed) {
        return super.processKeyBinding(key, e, condition, pressed)
                || pressed && condition == WHEN_ANCESTOR_OF_FOCUSED_COMPONENT
                && io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope.of(this).host() != null
                && io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectCommands.perform(key, manager.getSelectedNodes());
    }

    private boolean hasFocusInside() {
        java.awt.Component focus = java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        return focus != null && javax.swing.SwingUtilities.isDescendingFrom(focus, this);
    }

    /** Selects a node, opens its parents and scrolls to it. Call on the EDT. */
    public void select(Node node) {
        try {
            manager.setSelectedNodes(new Node[] {node});
            activate();
            focusTree();
        } catch (java.beans.PropertyVetoException ex) {
            // somebody keeps the selection
        }
    }

    public void focusTree() {
        view.requestFocusInWindow();
    }

    /** "Collapse All" of the tab menu (the layer puts it in the place of NetBeans' own): the tree it was opened on. */
    public static java.awt.event.ActionListener collapseAction() {
        return e -> {
            java.awt.Component c = e.getSource() instanceof java.awt.Component ? (java.awt.Component) e.getSource() : null;
            javax.swing.JPopupMenu menu = (javax.swing.JPopupMenu) javax.swing.SwingUtilities.getAncestorOfClass(
                    javax.swing.JPopupMenu.class, c);
            NodeTree tree = menu == null ? null : (NodeTree) javax.swing.SwingUtilities.getAncestorOfClass(
                    NodeTree.class, menu.getInvoker());
            if (tree != null) {
                for (Node n : tree.manager.getRootContext().getChildren().getNodes()) {
                    tree.view.collapseNode(n);
                }
            }
        };
    }

    /** Opens a node of the tree (e.g. the project node of a project window). */
    public void expand(org.openide.nodes.Node node) {
        view.expandNode(node);
    }

    /** The context menu of the selection (nothing selected: of the free area), as on a right click (E2E). */
    public JPopupMenu contextMenu() {
        Node[] selected = manager.getSelectedNodes();
        return selected.length == 0 ? manager.getRootContext().getContextMenu()
                : Utilities.actionsToPopup(org.openide.nodes.NodeOp.findActions(selected), view);
    }

    @Override
    public ExplorerManager getExplorerManager() {
        return manager;
    }
}
