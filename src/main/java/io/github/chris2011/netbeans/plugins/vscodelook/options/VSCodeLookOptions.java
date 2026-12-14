package io.github.chris2011.netbeans.plugins.vscodelook.options;

import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;

import java.awt.FlowLayout;
import java.util.Map;
import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import org.netbeans.spi.options.OptionsPanelController;
import org.openide.util.HelpCtx;
import org.openide.util.Lookup;
import org.openide.util.NbBundle.Messages;

/** Tools &gt; Options &gt; Appearance &gt; VS Code Look: the settings page with tree and search (SPEC.md 2e.3). */
@OptionsPanelController.SubRegistration(location = "Appearance", id = "VSCodeLook",
        displayName = "#OPT_VSCodeLook", keywords = "#KW_VSCodeLook", keywordsCategory = "Appearance/VSCodeLook")
@Messages({
    "OPT_VSCodeLook=VS Code Look",
    "KW_VSCodeLook=vs code activity bar side bar hover",
    "BTN_ResetOrder=Reset Activity Bar Order"
})
public final class VSCodeLookOptions extends OptionsPanelController {

    private final PropertyChangeSupport pcs = new PropertyChangeSupport(this);
    private SettingsPage page;
    private boolean resetOrder;

    @Override
    public JComponent getComponent(Lookup masterLookup) {
        if (page == null) {
            JButton reset = new JButton(Bundle.BTN_ResetOrder());
            reset.addActionListener(e -> {
                resetOrder = true;
                pcs.firePropertyChange(PROP_CHANGED, false, true);
            });
            JPanel extra = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 4));
            extra.add(reset);
            page = new SettingsPage(Map.of("sideBar", extra), () -> pcs.firePropertyChange(PROP_CHANGED, false, true));
        }
        return page.view;
    }

    @Override
    public void update() {
        getComponent(Lookup.EMPTY);
        page.reload();
        resetOrder = false;
    }

    @Override
    public void applyChanges() {
        page.apply();
        if (resetOrder) {
            resetOrder = false;
            Settings.prefs().remove(Settings.ITEM_ORDER);
            javax.swing.SwingUtilities.invokeLater(() -> { // rebuild the bar in the default order
                ActivityBar.uninstall();
                ActivityBar.install();
            });
        }
    }

    @Override
    public void cancel() {
        resetOrder = false;
        if (page != null) {
            page.reload();
        }
    }

    @Override
    public boolean isValid() {
        return true;
    }

    @Override
    public boolean isChanged() {
        return page != null && (page.isChanged() || resetOrder);
    }

    @Override
    public HelpCtx getHelpCtx() {
        return null;
    }

    @Override
    public void addPropertyChangeListener(PropertyChangeListener l) {
        pcs.addPropertyChangeListener(l);
    }

    @Override
    public void removePropertyChangeListener(PropertyChangeListener l) {
        pcs.removePropertyChangeListener(l);
    }
}
