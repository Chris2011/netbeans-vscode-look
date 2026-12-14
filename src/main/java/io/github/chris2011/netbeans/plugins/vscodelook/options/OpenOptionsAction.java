package io.github.chris2011.netbeans.plugins.vscodelook.options;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import org.openide.awt.ActionID;
import org.openide.awt.ActionRegistration;
import org.openide.util.NbBundle.Messages;

/** Tools › Options: the options dialog with the tree of all pages (replaces NetBeans' entry through the layer). */
@ActionID(category = "Window", id = "io.github.chris2011.netbeans.plugins.vscodelook.OpenOptions")
@ActionRegistration(displayName = "#CTL_OpenOptions", iconBase = "io/github/chris2011/netbeans/plugins/vscodelook/icons/settings.svg")
@Messages("CTL_OpenOptions=&Options")
public final class OpenOptionsAction implements ActionListener {

    @Override
    public void actionPerformed(ActionEvent e) {
        OptionsWindow.open(null);
    }
}
