package io.github.chris2011.netbeans.plugins.vscodelook.plugins;

import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityHost;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import java.awt.Dialog;
import java.awt.Frame;
import javax.swing.JDialog;
import javax.swing.SwingUtilities;
import org.openide.DialogDescriptor;

/**
 * Tools &gt; Plugins and every other place that opens NetBeans' plugin manager shows the Plugins view of the side bar
 * instead, in the window the user is in. The manager asks the dialog service for its dialog; the service in front
 * ({@code OptionsRedirect}) asks here first. "Plugin Manager..." in the view's menu still opens the old one.
 */
public final class PluginsRedirect {

    /** Content of NetBeans' plugin manager; its class is not public. */
    private static final String CLASSIC = "org.netbeans.modules.autoupdate.ui.PluginManagerUI";
    private static boolean classicNext;

    private PluginsRedirect() {
    }

    /** The next plugin manager is NetBeans' own. */
    static void allowClassic() {
        classicNext = true;
    }

    /** A stand-in for the plugin manager's dialog, or null when {@code descriptor} is something else. */
    public static Dialog dialog(DialogDescriptor descriptor) {
        Object content = descriptor.getMessage();
        if (content == null || !CLASSIC.equals(content.getClass().getName())) {
            return null;
        }
        if (classicNext) {
            classicNext = false;
            return null;
        }
        return new StandIn();
    }

    /** Shows the Plugins view in the window the user is in. Call on the EDT. */
    static void show() {
        ActivityHost host = ProjectScope.active().host();
        if (host != null) {
            host.show("plugins");
        } else {
            SideBar.show("plugins", true);
        }
    }

    /** Never visible: shown means showing the view; then it closes, so NetBeans is ready for the next call. */
    private static final class StandIn extends JDialog {

        StandIn() {
            super((Frame) null);
            pack(); // a dialog without a native window would not tell its listeners that it closed
        }

        @Override
        public void setVisible(boolean visible) {
            if (visible) {
                PluginsRedirect.show();
                SwingUtilities.invokeLater(this::dispose); // the caller adds its window listener after showing
            }
        }
    }
}
