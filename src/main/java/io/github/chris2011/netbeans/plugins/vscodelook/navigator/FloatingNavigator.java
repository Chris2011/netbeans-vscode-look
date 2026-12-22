package io.github.chris2011.netbeans.plugins.vscodelook.navigator;

import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import org.openide.awt.ActionID;
import org.openide.awt.ActionReference;
import org.openide.awt.ActionReferences;
import org.openide.awt.ActionRegistration;
import org.openide.util.NbBundle.Messages;
import org.openide.windows.WindowManager;

/** Window, Floating Navigator (Ctrl+Alt+F12): {@link NavigatorWindow}. */
@ActionID(category = "Window", id = "io.github.chris2011.netbeans.plugins.vscodelook.FloatingNavigator")
@ActionRegistration(displayName = "#CTL_FloatingNavigator")
@ActionReferences({
    @ActionReference(path = "Menu/Window", position = 510),
    @ActionReference(path = "Shortcuts", name = "DO-F12")
})
@Messages("CTL_FloatingNavigator=Floating Navigator")
public final class FloatingNavigator implements ActionListener {

    @Override
    public void actionPerformed(ActionEvent e) {
        Window w = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
        while (w != null && !(w instanceof java.awt.Frame) && w.getOwner() != null) {
            w = w.getOwner();
        }
        NavigatorWindow.open(w instanceof java.awt.Frame && w.isShowing() ? w : WindowManager.getDefault().getMainWindow());
    }
}
