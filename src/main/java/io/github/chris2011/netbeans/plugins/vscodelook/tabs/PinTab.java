package io.github.chris2011.netbeans.plugins.vscodelook.tabs;

import java.awt.event.ActionEvent;
import javax.swing.AbstractAction;
import javax.swing.Action;
import org.openide.awt.ActionID;
import org.openide.awt.ActionReference;
import org.openide.awt.ActionReferences;
import org.openide.awt.ActionRegistration;
import org.openide.util.ContextAwareAction;
import org.openide.util.Lookup;
import org.openide.util.NbBundle.Messages;
import org.openide.windows.TopComponent;

/** Pin Tab / Unpin Tab in the menu of an editor tab; Pin or Unpin Editor Tab in the Window menu and the palette. */
@ActionID(category = "Window", id = "io.github.chris2011.netbeans.plugins.vscodelook.PinTab")
@ActionRegistration(displayName = "#CTL_PinTab", lazy = false)
@ActionReferences({
    @ActionReference(path = "Editors/TabActions", position = 50),
    @ActionReference(path = "Menu/Window", position = 20350)
})
@Messages("CTL_PinTab=Pin or Unpin Editor Tab")
public final class PinTab extends AbstractAction implements ContextAwareAction {

    /** null: the editor in use. */
    private final TopComponent tab;

    public PinTab() {
        this(null, Bundle.CTL_PinTab());
    }

    private PinTab(TopComponent tab, String name) {
        super(name);
        this.tab = tab;
    }

    @Override
    public Action createContextAwareInstance(Lookup context) {
        TopComponent tc = PinnedTabs.tab(context);
        if (tc == null) {
            return this;
        }
        PinTab a = new PinTab(tc, PinnedTabs.isPinned(tc) ? "Unpin Tab" : "Pin Tab");
        a.setEnabled(PinnedTabs.canPin(tc));
        return a;
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        TopComponent tc = tab != null ? tab : PinnedTabs.tab(null);
        if (tc != null) {
            PinnedTabs.set(tc, !PinnedTabs.isPinned(tc));
        }
    }
}
