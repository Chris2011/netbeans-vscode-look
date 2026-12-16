package io.github.chris2011.netbeans.plugins.vscodelook.project;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import java.io.File;
import javax.swing.JLabel;
import org.openide.windows.TopComponent;

/**
 * Keeps a project window open while no file is: NetBeans removes a window without tabs. Not seen itself, the window
 * shows {@link #hints()} then ({@link ProjectLayout}); it goes when a file opens and comes back when the last closes.
 */
final class EmptyEditor extends TopComponent {

    final File dir;

    EmptyEditor(File dir, String project) {
        this.dir = dir;
        setName(project);
        putClientProperty(PROP_MAXIMIZATION_DISABLED, Boolean.TRUE);
    }

    /** VS Code's empty editor: the shortcuts to start from. */
    static JLabel hints() {
        JLabel hints = new JLabel("<html><table cellpadding=4>"
                + row("Show All Commands", "Ctrl+Shift+P")
                + row("Go to File", "Ctrl+P")
                + row("Find in Files", "Ctrl+Shift+F")
                + row("Toggle Terminal", "Ctrl+`")
                + "</table>");
        hints.setForeground(Colors.color("descriptionForeground", "#9D9D9D", "#606060"));
        return hints;
    }

    private static String row(String what, String keys) {
        return "<tr><td align=right>" + what + "</td><td><b>" + keys + "</b></td></tr>";
    }

    @Override
    public int getPersistenceType() {
        return PERSISTENCE_NEVER; // made again when the window is restored
    }
}
