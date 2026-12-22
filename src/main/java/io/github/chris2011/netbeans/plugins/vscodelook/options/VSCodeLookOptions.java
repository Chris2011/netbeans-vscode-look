package io.github.chris2011.netbeans.plugins.vscodelook.options;

import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.SettingDef;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.SettingsRegistry;

import java.awt.FlowLayout;
import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import org.netbeans.spi.options.OptionsPanelController;
import org.openide.util.HelpCtx;
import org.openide.util.Lookup;
import org.openide.util.NbBundle.Messages;

/**
 * Tools &gt; Options &gt; Appearance &gt; VS Code Look (SPEC.md 2e.3): in our options dialog a page for each category of the
 * settings, below this one in the tree; in NetBeans' own dialog all on one page.
 */
@OptionsPanelController.SubRegistration(location = "Appearance", id = "VSCodeLook",
        displayName = "#OPT_VSCodeLook", keywords = "#KW_VSCodeLook", keywordsCategory = "Appearance/VSCodeLook")
@Messages({
    "OPT_VSCodeLook=VS Code Look",
    "KW_VSCodeLook=vs code activity bar side bar hover",
    "BTN_ResetOrder=Reset Activity Bar Order"
})
public final class VSCodeLookOptions extends OptionsPanelController {

    static final String PATH = "Appearance/VSCodeLook";

    private final PropertyChangeSupport pcs = new PropertyChangeSupport(this);
    private final Collection<String> categories;
    private SettingsPage page;
    private boolean resetOrder;

    /** Every category, for NetBeans' own dialog. */
    public VSCodeLookOptions() {
        this(SettingsRegistry.CATEGORIES.keySet());
    }

    private VSCodeLookOptions(Collection<String> categories) {
        this.categories = categories;
    }

    /** A page for each category; its keywords are all texts of its settings, so the search of the dialog finds them. */
    static List<AllOptions.Page> pages() {
        List<AllOptions.Page> pages = new ArrayList<>();
        SettingsRegistry.CATEGORIES.forEach((id, title) -> pages.add(new AllOptions.Page(PATH + "/" + id, title, null,
                SettingsRegistry.inCategory(id).stream().map(SettingDef::searchText).collect(Collectors.joining(" ")),
                () -> new VSCodeLookOptions(List.of(id)))));
        return pages;
    }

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
            page = new SettingsPage(categories, Map.of("sideBar", extra), () -> pcs.firePropertyChange(PROP_CHANGED, false, true));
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
