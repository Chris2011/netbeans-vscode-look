package io.github.chris2011.netbeans.plugins.vscodelook.theme;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.AbstractAction;
import javax.swing.ButtonGroup;
import javax.swing.Icon;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JColorChooser;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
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

    /** Two options for all windows, each on or off by itself; then the color of this window, shown on it while the mouse is over one. */
    static JPopupMenu menu(ProjectScope scope, Window window) {
        JPopupMenu menu = new JPopupMenu();
        menu.setName("workspace.color");
        menu.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
            }

            @Override
            public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
                WorkspaceColors.endPreview();
            }

            @Override
            public void popupMenuCanceled(PopupMenuEvent e) {
            }
        });
        option(menu, "Automatic for Every Window", WorkspaceColors.automatic(), on -> Settings.prefs().put(WorkspaceColors.KEY, on ? "auto" : "off"));
        option(menu, "No Color for the Main Window", !Settings.prefs().getBoolean(WorkspaceColors.MAIN, true),
                on -> Settings.prefs().putBoolean(WorkspaceColors.MAIN, !on));
        menu.addSeparator();
        ButtonGroup group = new ButtonGroup();
        String now = WorkspaceColors.chosen(scope);
        add(menu, group, "Default", null, now == null, window, () -> WorkspaceColors.unchosen(scope), () -> WorkspaceColors.choose(scope, null));
        add(menu, group, "No Color", null, WorkspaceColors.NONE.equals(now), window, () -> null, () -> WorkspaceColors.choose(scope, WorkspaceColors.NONE));
        WorkspaceColors.THEMES.forEach((name, color) -> add(menu, group, name, Color.decode(color), color.equalsIgnoreCase(now), window,
                () -> Color.decode(color), () -> choose(scope, color)));
        menu.addSeparator();
        boolean own = now != null && !WorkspaceColors.NONE.equals(now) && WorkspaceColors.THEMES.values().stream().noneMatch(now::equalsIgnoreCase);
        Color start = own ? Color.decode(now) : new Color(0x0B4F9E);
        add(menu, group, "Other Color…", own ? start : null, own, window, () -> own ? start : null, () -> {
            JColorChooser chooser = new JColorChooser(start);
            chooser.getSelectionModel().addChangeListener(e -> WorkspaceColors.preview(window, chooser.getColor()));
            JColorChooser.createDialog(window, "Workspace Color", true, chooser,
                    e -> choose(scope, String.format("#%06X", chooser.getColor().getRGB() & 0xFFFFFF)), null).setVisible(true);
            WorkspaceColors.endPreview();
        });
        return menu;
    }

    /** A color chosen for the main window is meant to be seen. */
    private static void choose(ProjectScope scope, String color) {
        if (scope == ProjectScope.MAIN) {
            Settings.prefs().putBoolean(WorkspaceColors.MAIN, true);
        }
        WorkspaceColors.choose(scope, color);
    }

    /** The menu stays open for the other one. */
    private static void option(JPopupMenu menu, String text, boolean selected, Consumer<Boolean> set) {
        JCheckBoxMenuItem item = new JCheckBoxMenuItem(text, selected);
        item.putClientProperty("CheckBoxMenuItem.doNotCloseOnMouseClick", true);
        item.addActionListener(e -> set.accept(item.isSelected()));
        item.addChangeListener(e -> {
            if (item.isArmed()) {
                WorkspaceColors.endPreview();
            }
        });
        menu.add(item);
    }

    private static void add(JPopupMenu menu, ButtonGroup group, String text, Color color, boolean selected, Window window, Supplier<Color> preview, Runnable r) {
        JRadioButtonMenuItem item = new JRadioButtonMenuItem(text, color == null ? null : new Swatch(WorkspaceColors.fit(color, Colors.isDark())), selected);
        item.addActionListener(e -> r.run());
        item.addChangeListener(e -> {
            if (item.isArmed()) {
                WorkspaceColors.preview(window, preview.get());
            }
        });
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
