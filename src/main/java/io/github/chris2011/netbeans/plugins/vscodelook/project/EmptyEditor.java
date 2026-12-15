package io.github.chris2011.netbeans.plugins.vscodelook.project;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import java.awt.BorderLayout;
import java.awt.GridBagLayout;
import java.io.File;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import org.openide.windows.TopComponent;

/**
 * The editor area of a project window while no file is open (VS Code's empty editor): the shortcuts to start from.
 * NetBeans removes a window without tabs, so this tab keeps the window; it goes when a file opens and comes back when
 * the last file closes (SPEC.md 3). The project itself is the side bar's Explorer, not a tab.
 */
final class EmptyEditor extends TopComponent {

    final File dir;

    EmptyEditor(File dir, String project) {
        this.dir = dir;
        setName(project);
        setToolTipText(dir.getAbsolutePath());
        setLayout(new BorderLayout());
        JLabel hints = new JLabel("<html><table cellpadding=4>"
                + row("Show All Commands", "Ctrl+Shift+P")
                + row("Go to File", "Ctrl+P")
                + row("Find in Files", "Ctrl+Shift+F")
                + row("Toggle Terminal", "Ctrl+`")
                + "</table>");
        hints.setForeground(Colors.color("descriptionForeground", "#9D9D9D", "#606060"));
        javax.swing.JPanel center = new javax.swing.JPanel(new GridBagLayout());
        center.setOpaque(false);
        center.add(hints);
        center.setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));
        add(center, BorderLayout.CENTER);
        putClientProperty(PROP_MAXIMIZATION_DISABLED, Boolean.TRUE);
    }

    private static String row(String what, String keys) {
        return "<tr><td align=right>" + what + "</td><td><b>" + keys + "</b></td></tr>";
    }

    @Override
    public int getPersistenceType() {
        return PERSISTENCE_NEVER; // made again when the window is restored
    }
}
