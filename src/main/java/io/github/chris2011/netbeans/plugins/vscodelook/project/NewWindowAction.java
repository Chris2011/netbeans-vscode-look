package io.github.chris2011.netbeans.plugins.vscodelook.project;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import org.openide.awt.ActionID;
import org.openide.awt.ActionReference;
import org.openide.awt.ActionReferences;
import org.openide.awt.ActionRegistration;
import org.openide.util.NbBundle.Messages;

/**
 * File › New Window (Ctrl+Shift+Alt+N), as in VS Code: a new window without projects that shows the start page; the
 * projects opened from it open there (SPEC.md 3).
 */
@ActionID(category = "Window", id = "io.github.chris2011.netbeans.plugins.vscodelook.NewWindowAction")
@ActionRegistration(displayName = "#CTL_NewWindow")
@ActionReferences({
    @ActionReference(path = "Menu/File", position = 150),
    @ActionReference(path = "ProjectsTabActions", position = 450),
    @ActionReference(path = "Shortcuts", name = "DSA-N")
})
@Messages("CTL_NewWindow=New &Window")
public final class NewWindowAction implements ActionListener {

    @Override
    public void actionPerformed(ActionEvent e) {
        ProjectWindows.openEmpty();
    }
}
