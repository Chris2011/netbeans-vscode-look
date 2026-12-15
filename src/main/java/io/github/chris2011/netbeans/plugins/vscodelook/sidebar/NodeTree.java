package io.github.chris2011.netbeans.plugins.vscodelook.sidebar;

import java.awt.BorderLayout;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import javax.swing.ActionMap;
import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.text.DefaultEditorKit;
import org.openide.explorer.ExplorerManager;
import org.openide.explorer.ExplorerUtils;
import org.openide.explorer.view.BeanTreeView;
import org.openide.nodes.Node;
import org.openide.util.Lookup;
import org.openide.util.Utilities;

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
        add(view, BorderLayout.CENTER);
        ActionMap map = getActionMap();
        map.put(DefaultEditorKit.copyAction, ExplorerUtils.actionCopy(manager));
        map.put(DefaultEditorKit.cutAction, ExplorerUtils.actionCut(manager));
        map.put(DefaultEditorKit.pasteAction, ExplorerUtils.actionPaste(manager));
        map.put("delete", ExplorerUtils.actionDelete(manager, true));
        lookup = ExplorerUtils.createLookup(manager, map);
        manager.addPropertyChangeListener(e -> {
            if (ExplorerManager.PROP_SELECTED_NODES.equals(e.getPropertyName()) && hasFocusInside()) {
                activate();
            }
        });
        view.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                activate();
            }
        });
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

    private boolean hasFocusInside() {
        java.awt.Component focus = java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        return focus != null && javax.swing.SwingUtilities.isDescendingFrom(focus, this);
    }

    /** Opens a node of the tree (e.g. the project node of a project window). */
    public void expand(org.openide.nodes.Node node) {
        view.expandNode(node);
    }

    /** The context menu of the selection, built as the tree builds it on a right click (E2E). */
    public JPopupMenu contextMenu() {
        Node[] selected = manager.getSelectedNodes();
        return Utilities.actionsToPopup(selected.length == 0 ? new javax.swing.Action[0]
                : org.openide.nodes.NodeOp.findActions(selected), view);
    }

    @Override
    public ExplorerManager getExplorerManager() {
        return manager;
    }
}
