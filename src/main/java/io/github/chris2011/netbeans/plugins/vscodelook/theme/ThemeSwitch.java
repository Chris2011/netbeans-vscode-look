package io.github.chris2011.netbeans.plugins.vscodelook.theme;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.options.AllOptions;
import java.awt.Component;
import java.awt.Container;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.JComboBox;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import org.netbeans.spi.options.OptionsPanelController;
import org.openide.filesystems.FileUtil;
import org.openide.util.NbPreferences;

/**
 * Dark or light without a restart. NetBeans listens to the look and feel and puts its own values in again; the editor
 * colors change with the profile of Options &gt; Fonts &amp; Colors. Both are kept for the next start.
 */
public final class ThemeSwitch {

    private static final Logger LOG = Logger.getLogger(ThemeSwitch.class.getName());

    private ThemeSwitch() {
    }

    public static void toggle() {
        set(!Colors.isDark());
    }

    /** Call on the EDT. */
    public static void set(boolean dark) {
        LookRefresh.remember();
        try {
            UIManager.setLookAndFeel(dark ? new FlatDarkLaf() : new FlatLightLaf());
        } catch (UnsupportedLookAndFeelException ex) {
            LOG.log(Level.WARNING, "The theme cannot be changed", ex);
            return;
        }
        NbPreferences.root().node("laf").put("laf", (dark ? FlatDarkLaf.class : FlatLightLaf.class).getName()); // as the options do
        editorProfile(dark ? "FlatLaf Dark" : "FlatLaf Light");
        Zoom.apply(); // the font of the new look and feel, then all windows
    }

    /** Chooses the profile on the options page, which the public options API hands out. */
    private static void editorProfile(String name) {
        AllOptions.Page page = AllOptions.find(AllOptions.load(FileUtil.getConfigRoot()), "FontsAndColors");
        OptionsPanelController controller = page == null ? null : page.create();
        if (controller == null) {
            return;
        }
        Container ui = controller.getComponent(controller.getLookup());
        controller.update();
        JComboBox<?> profiles = boxWith(ui, name);
        if (profiles == null) {
            LOG.info("No editor colors named " + name);
            controller.cancel();
            return;
        }
        profiles.setSelectedItem(name);
        controller.applyChanges();
    }

    private static JComboBox<?> boxWith(Container in, String item) {
        for (Component c : in.getComponents()) {
            if (c instanceof JComboBox) {
                for (int i = 0; i < ((JComboBox<?>) c).getItemCount(); i++) {
                    if (item.equals(((JComboBox<?>) c).getItemAt(i))) {
                        return (JComboBox<?>) c;
                    }
                }
            }
            JComboBox<?> deeper = c instanceof Container ? boxWith((Container) c, item) : null;
            if (deeper != null) {
                return deeper;
            }
        }
        return null;
    }
}
