package io.github.chris2011.netbeans.plugins.vscodelook.theme;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.options.AllOptions;
import java.awt.Component;
import java.awt.Container;
import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.JComboBox;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import javax.swing.event.ListDataEvent;
import javax.swing.event.ListDataListener;
import org.netbeans.api.progress.ProgressHandle;
import org.netbeans.modules.progress.spi.Controller;
import org.netbeans.modules.progress.spi.InternalHandle;
import org.netbeans.modules.progress.spi.TaskModel;
import org.netbeans.spi.options.OptionsPanelController;
import org.openide.filesystems.FileSystem;
import org.openide.filesystems.FileUtil;
import org.openide.util.NbPreferences;
import org.openide.util.RequestProcessor;

/**
 * Dark or light without a restart. NetBeans listens to the look and feel and puts its own values in again; the editor
 * colors change with the profile of Options &gt; Fonts &amp; Colors. Both are kept for the next start.
 */
public final class ThemeSwitch {

    private static final Logger LOG = Logger.getLogger(ThemeSwitch.class.getName());

    private static final RequestProcessor RP = new RequestProcessor(ThemeSwitch.class);
    private static boolean busy;

    private ThemeSwitch() {
    }

    public static void toggle() {
        set(!Colors.isDark());
    }

    /** A switch is under way; another one waits for nobody and is dropped. */
    public static boolean busy() {
        return busy;
    }

    /**
     * Writing the editor colors takes NetBeans some seconds (a file for each kind of mark in the editor). That is done in the
     * background, as its options dialog does it; then everything changes at once. Call on the EDT.
     */
    public static void set(boolean dark) {
        if (busy) {
            return;
        }
        busy = true;
        String name = dark ? "Switching to the dark theme" : "Switching to the light theme";
        TaskModel tasks = Controller.getDefault().getModel();
        ListDataListener front = new ListDataListener() { // the status bar shows one task: this one, not the scanning of projects
            @Override
            public void intervalAdded(ListDataEvent e) {
                for (InternalHandle h : tasks.getHandles()) {
                    if (name.equals(h.getDisplayName())) {
                        SwingUtilities.invokeLater(h::requestExplicitSelection); // not while the list changes
                    }
                }
            }

            @Override
            public void intervalRemoved(ListDataEvent e) {
            }

            @Override
            public void contentsChanged(ListDataEvent e) {
            }
        };
        tasks.addListDataListener(front);
        ProgressHandle progress = ProgressHandle.createHandle(name);
        progress.setInitialDelay(0);
        progress.start();
        OptionsPanelController colors = null;
        try {
            colors = editorProfile(dark ? "FlatLaf Dark" : "FlatLaf Light");
        } catch (RuntimeException ex) {
            LOG.log(Level.WARNING, "The editor colors cannot be changed", ex);
        }
        OptionsPanelController page = colors;
        RP.post(() -> {
            try {
                if (page != null) { // many files are one change: NetBeans looks at its folders once, not after each of them
                    FileUtil.runAtomicAction((FileSystem.AtomicAction) page::applyChanges);
                }
            } catch (IOException | RuntimeException ex) {
                LOG.log(Level.WARNING, "The editor colors cannot be changed", ex);
            } finally {
                SwingUtilities.invokeLater(() -> {
                    try {
                        windows(dark);
                    } finally {
                        busy = false;
                        tasks.removeListDataListener(front);
                        progress.finish();
                    }
                });
            }
        });
    }

    private static void windows(boolean dark) {
        LookRefresh.remember();
        try {
            UIManager.setLookAndFeel(dark ? new FlatDarkLaf() : new FlatLightLaf());
        } catch (UnsupportedLookAndFeelException ex) {
            LOG.log(Level.WARNING, "The theme cannot be changed", ex);
            return;
        }
        NbPreferences.root().node("laf").put("laf", (dark ? FlatDarkLaf.class : FlatLightLaf.class).getName()); // as the options do
        Zoom.apply(); // the font of the new look and feel, then all windows
    }

    /** Chooses the profile on the options page, which the public options API hands out; null: there is none. */
    private static OptionsPanelController editorProfile(String name) {
        AllOptions.Page page = AllOptions.find(AllOptions.load(FileUtil.getConfigRoot()), "FontsAndColors");
        OptionsPanelController controller = page == null ? null : page.create();
        if (controller == null) {
            return null;
        }
        Container ui = controller.getComponent(controller.getLookup());
        controller.update();
        JComboBox<?> profiles = boxWith(ui, name);
        if (profiles == null) {
            LOG.info("No editor colors named " + name);
            controller.cancel();
            return null;
        }
        profiles.setSelectedItem(name);
        return controller;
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
