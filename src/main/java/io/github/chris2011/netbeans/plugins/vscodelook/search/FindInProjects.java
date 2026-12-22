package io.github.chris2011.netbeans.plugins.vscodelook.search;

import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityHost;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import java.awt.Component;
import java.awt.KeyboardFocusManager;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.text.JTextComponent;
import org.netbeans.api.editor.EditorRegistry;
import org.openide.awt.ActionID;
import org.openide.awt.ActionRegistration;
import org.openide.util.NbBundle.Messages;

/**
 * Find in Projects (Ctrl+Shift+F) opens the Search view of the side bar instead of NetBeans' dialog (SPEC.md 2z): the
 * text selected in the editor goes into the search field, the scope is chosen there as in NetBeans' dialog.
 */
@ActionID(category = "Edit", id = "io.github.chris2011.netbeans.plugins.vscodelook.FindInProjects")
@ActionRegistration(displayName = "#CTL_FindInProjects")
@Messages("CTL_FindInProjects=Find in Projects…")
public final class FindInProjects implements ActionListener {

    @Override
    public void actionPerformed(ActionEvent e) {
        Component owner = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        String text = selection(EditorRegistry.lastFocusedComponent());
        ActivityHost host = owner == null ? null : ProjectScope.of(owner).host();
        if (host != null) {
            host.searchFor(text);
        } else {
            SideBar.searchFor(text);
        }
    }

    /** The selected text of one line; null: none, the search field keeps its text. */
    static String selection(JTextComponent editor) {
        String s = editor == null ? null : editor.getSelectedText();
        return s == null || s.isEmpty() || s.contains("\n") ? null : s;
    }
}
