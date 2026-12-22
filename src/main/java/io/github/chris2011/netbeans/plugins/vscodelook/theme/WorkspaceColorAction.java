package io.github.chris2011.netbeans.plugins.vscodelook.theme;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Window;
import java.awt.event.ActionEvent;
import javax.swing.AbstractAction;
import javax.swing.ButtonGroup;
import javax.swing.Icon;
import javax.swing.JColorChooser;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import org.openide.awt.ActionID;
import org.openide.awt.ActionReference;
import org.openide.awt.ActionRegistration;
import org.openide.util.NbBundle.Messages;
import org.openide.windows.WindowManager;

/** View, Workspace Color…: the color of the window in use ({@link WorkspaceColors}); in the palette, too. */
@ActionID(category = "View", id = "io.github.chris2011.netbeans.plugins.vscodelook.WorkspaceColor")
@ActionRegistration(displayName = "#CTL_WorkspaceColor", lazy = false)
@ActionReference(path = "Menu/View", position = 1199)
@Messages("CTL_WorkspaceColor=Workspace Color…")
public final class WorkspaceColorAction extends AbstractAction {

    public WorkspaceColorAction() {
        super(Bundle.CTL_WorkspaceColor());
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        ProjectScope scope = ProjectScope.active();
        Window w = WindowManager.getDefault().getMainWindow();
        for (java.util.Map.Entry<Window, ProjectScope> i : ProjectScope.windows().entrySet()) {
            w = i.getValue() == scope ? i.getKey() : w;
        }
        JPopupMenu menu = menu(scope, w);
        menu.show(w, Math.max(0, (w.getWidth() - menu.getPreferredSize().width) / 2), Zoom.scale(60));
    }

    static JPopupMenu menu(ProjectScope scope, Component parent) {
        JPopupMenu menu = new JPopupMenu();
        menu.setName("workspace.color");
        ButtonGroup group = new ButtonGroup();
        String now = WorkspaceColors.chosen(scope);
        boolean auto = WorkspaceColors.automatic();
        boolean main = scope == ProjectScope.MAIN;
        // the main window without a color stays so with every project
        boolean none = main && !Settings.prefs().getBoolean(WorkspaceColors.MAIN, true);
        add(menu, group, main ? "No Color for the Main Window" : "No Color", null, none || WorkspaceColors.NONE.equals(now) || now == null && !auto, () -> {
            if (main) {
                Settings.prefs().putBoolean(WorkspaceColors.MAIN, false);
            } else {
                WorkspaceColors.choose(scope, auto ? WorkspaceColors.NONE : null);
            }
        });
        add(menu, group, "Automatic for Every Window", null, !none && now == null && auto, () -> {
            Settings.prefs().put(WorkspaceColors.KEY, "auto");
            choose(scope, null);
        });
        menu.addSeparator();
        WorkspaceColors.THEMES.forEach((name, color) -> add(menu, group, name, Color.decode(color), !none && color.equalsIgnoreCase(now),
                () -> choose(scope, color)));
        menu.addSeparator();
        boolean own = !none && now != null && !WorkspaceColors.NONE.equals(now)
                && WorkspaceColors.THEMES.values().stream().noneMatch(now::equalsIgnoreCase);
        add(menu, group, "Other Color…", own ? Color.decode(now) : null, own, () -> {
            Color c = JColorChooser.showDialog(parent, "Workspace Color", own ? Color.decode(now) : new Color(0x0B4F9E));
            if (c != null) {
                choose(scope, String.format("#%06X", c.getRGB() & 0xFFFFFF));
            }
        });
        return menu;
    }

    private static void choose(ProjectScope scope, String color) {
        if (scope == ProjectScope.MAIN) {
            Settings.prefs().putBoolean(WorkspaceColors.MAIN, true);
        }
        WorkspaceColors.choose(scope, color);
    }

    private static void add(JPopupMenu menu, ButtonGroup group, String text, Color color, boolean selected, Runnable r) {
        JRadioButtonMenuItem item = new JRadioButtonMenuItem(text, color == null ? null : new Swatch(WorkspaceColors.fit(color, Colors.isDark())), selected);
        item.addActionListener(e -> r.run());
        group.add(item);
        menu.add(item);
    }

    private static final class Swatch implements Icon {
        private final Color color;

        Swatch(Color color) {
            this.color = color;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            g.setColor(color);
            g.fillRect(x, y, getIconWidth(), getIconHeight());
            g.setColor(Color.GRAY);
            g.drawRect(x, y, getIconWidth() - 1, getIconHeight() - 1);
        }

        @Override
        public int getIconWidth() {
            return Zoom.scale(24);
        }

        @Override
        public int getIconHeight() {
            return Zoom.scale(14);
        }
    }
}
