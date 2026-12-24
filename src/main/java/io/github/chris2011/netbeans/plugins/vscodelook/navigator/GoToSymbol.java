package io.github.chris2011.netbeans.plugins.vscodelook.navigator;

import io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.KeyboardFocusManager;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import javax.swing.BorderFactory;
import javax.swing.JPopupMenu;
import javax.swing.JRootPane;
import javax.swing.SwingUtilities;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import javax.swing.text.JTextComponent;
import org.netbeans.api.editor.EditorRegistry;
import org.openide.awt.ActionID;
import org.openide.awt.ActionReference;
import org.openide.awt.ActionReferences;
import org.openide.awt.ActionRegistration;
import org.openide.loaders.DataObject;
import org.openide.util.NbBundle.Messages;
import org.openide.util.Utilities;
import org.openide.windows.TopComponent;

/**
 * Navigate, Go to Symbol in Editor (Ctrl+Alt+F12; the layer puts it in the place of NetBeans' Members and File Members,
 * Ctrl+Shift+F12 and Ctrl+F12, which need NetBeans' own Navigator window, and that one stays closed): the symbols of the file in the middle of its window, like the list of
 * languages. Typing filters, Enter or a click goes there and closes it, Escape closes it ({@link NavigatorView}).
 */
@ActionID(category = "Window", id = "io.github.chris2011.netbeans.plugins.vscodelook.GoToSymbol")
@ActionRegistration(displayName = "#CTL_GoToSymbol")
@ActionReferences({
    @ActionReference(path = "Menu/GoTo", position = 350),
    @ActionReference(path = "Shortcuts", name = "DO-F12")
})
@Messages("CTL_GoToSymbol=Go to Symbol in Editor...")
public final class GoToSymbol implements ActionListener {

    @Override
    public void actionPerformed(ActionEvent e) {
        open();
    }

    /** For the layer, File Members: of the file selected in a tree, too. */
    public static ActionListener fileMembers() {
        return e -> {
            DataObject file = Utilities.actionsGlobalContext().lookup(DataObject.class);
            Component focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getPermanentFocusOwner();
            if (file == null || focus == null || focus == EditorRegistry.lastFocusedComponent()) {
                open();
            } else {
                open(file, focus);
            }
        };
    }

    /** The symbols of the editor in use; null: there is none. */
    public static NavigatorView open() {
        JTextComponent pane = EditorRegistry.lastFocusedComponent();
        TopComponent tc = pane == null ? null : (TopComponent) SwingUtilities.getAncestorOfClass(TopComponent.class, pane);
        DataObject file = tc == null || !pane.isShowing() ? null : tc.getLookup().lookup(DataObject.class);
        return file == null ? null : open(file, pane);
    }

    /** The symbols of a file, over the window of the component used now. */
    public static NavigatorView open(DataObject file, Component used) {
        JPopupMenu popup = new JPopupMenu();
        popup.setName("navigator.symbols");
        popup.setLayout(new BorderLayout());
        popup.setBorder(BorderFactory.createCompoundBorder(popup.getBorder(),
                BorderFactory.createEmptyBorder(Zoom.scale(4), Zoom.scale(4), Zoom.scale(4), Zoom.scale(4))));
        NavigatorView view = new NavigatorView(file, () -> {
            popup.setVisible(false);
            if (used instanceof JTextComponent) { // else the file opens now
                used.requestFocusInWindow();
            }
        });
        view.filter.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ESCAPE) {
                    popup.setVisible(false);
                    used.requestFocusInWindow();
                    e.consume();
                }
            }
        });
        popup.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
            }

            @Override
            public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
                view.leave();
            }

            @Override
            public void popupMenuCanceled(PopupMenuEvent e) {
            }
        });
        popup.add(view);
        JRootPane window = SwingUtilities.getRootPane(used);
        Dimension size = new Dimension(Math.min(Zoom.scale(460), window.getWidth()), Math.min(Zoom.scale(400), window.getHeight()));
        popup.setPreferredSize(size);
        popup.show(window, (window.getWidth() - size.width) / 2, (window.getHeight() - size.height) / 2);
        SwingUtilities.invokeLater(view::focusFilter);
        return view;
    }
}
