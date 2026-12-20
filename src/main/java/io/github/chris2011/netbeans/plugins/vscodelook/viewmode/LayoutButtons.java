package io.github.chris2011.netbeans.plugins.vscodelook.viewmode;

import io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.EnumMap;
import java.util.Map;
import java.util.prefs.PreferenceChangeListener;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeListener;

/**
 * At the right of the title bar, as in VS Code: show or hide the side bar, the panel and the right panel, and only the
 * editor; a right click on that lists all viewing modes. Then the switch between dark and light. Every window has its own.
 */
public final class LayoutButtons extends JPanel {

    /** Option: these buttons are shown. */
    public static final String SHOWN = "layoutButtons";
    /** Option: the switch between dark and light is shown. */
    public static final String THEME = "themeButton";

    private final ViewWindow view;
    private final Map<ViewWindow.Area, JToggleButton> areas = new EnumMap<>(ViewWindow.Area.class);
    private final JToggleButton editor;
    private final javax.swing.JButton theme = new javax.swing.JButton();
    private final ChangeListener changes = e -> update();
    private final PreferenceChangeListener option = e -> {
        if (SHOWN.equals(e.getKey()) || THEME.equals(e.getKey())) {
            SwingUtilities.invokeLater(this::update);
        }
    };

    /** In the main window's menu bar (layer). */
    public LayoutButtons() {
        this(MainWindowView.INSTANCE);
    }

    public LayoutButtons(ViewWindow view) {
        super(new FlowLayout(FlowLayout.CENTER, 4, 0));
        this.view = view;
        setOpaque(false);
        area(ViewWindow.Area.LEFT, "layout-left", "Toggle Side Bar");
        area(ViewWindow.Area.BOTTOM, "layout-bottom", "Toggle Panel");
        area(ViewWindow.Area.RIGHT, "layout-right", "Toggle Right Panel");
        editor = button("editor-only", "Editor Only (right click: all viewing modes)",
                () -> ViewModes.toggle(view, ViewMode.EDITOR_ONLY));
        editor.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                popup(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                popup(e);
            }

            private void popup(MouseEvent e) {
                if (e.isPopupTrigger()) {
                    ViewModeAction.popup(view).show(editor, 0, editor.getHeight());
                }
            }
        });
        theme.setFocusable(false);
        theme.putClientProperty("JButton.buttonType", "toolBarButton");
        theme.addActionListener(e -> SwingUtilities.invokeLater(io.github.chris2011.netbeans.plugins.vscodelook.theme.ThemeSwitch::toggle));
        io.github.chris2011.netbeans.plugins.vscodelook.theme.LookRefresh.with(theme, () -> {
            boolean dark = io.github.chris2011.netbeans.plugins.vscodelook.common.Colors.isDark();
            theme.setIcon(ActivityIcons.text(dark ? "light-mode" : "dark-mode", 18));
            theme.setToolTipText(dark ? "Light Theme" : "Dark Theme");
        });
        add(theme);
    }

    private void area(ViewWindow.Area area, String icon, String tip) {
        areas.put(area, button(icon, tip, () -> view.toggle(area)));
    }

    private JToggleButton button(String icon, String tip, Runnable r) {
        JToggleButton b = new JToggleButton(ActivityIcons.text(icon, 18));
        b.setToolTipText(tip);
        b.setFocusable(false);
        b.putClientProperty("JButton.buttonType", "toolBarButton");
        b.addActionListener(e -> {
            r.run();
            update(); // not what the click made of it, but what is
        });
        add(b);
        return b;
    }

    private void update() {
        boolean shown = Settings.prefs().getBoolean(SHOWN, true);
        theme.setVisible(Settings.prefs().getBoolean(THEME, true));
        setVisible(shown || theme.isVisible());
        editor.setVisible(shown);
        areas.forEach((area, b) -> {
            b.setVisible(shown);
            b.setSelected(view.isVisible(area));
        });
        editor.setSelected(ViewModes.current(view) != null);
    }

    @Override
    public void addNotify() {
        super.addNotify();
        ViewModes.addChangeListener(changes);
        Settings.prefs().addPreferenceChangeListener(option);
        SwingUtilities.invokeLater(this::update);
    }

    @Override
    public void removeNotify() {
        ViewModes.removeChangeListener(changes);
        try {
            Settings.prefs().removePreferenceChangeListener(option);
        } catch (IllegalArgumentException ex) {
            // was not listening
        }
        super.removeNotify();
    }

    @Override
    public Dimension getMinimumSize() { // the search box gives way
        return getPreferredSize();
    }

    @Override
    public Dimension getMaximumSize() {
        return getPreferredSize();
    }

    /** "LEFT BOTTOM": the buttons pressed (E2E). */
    public String report() {
        update();
        StringBuilder sb = new StringBuilder();
        areas.forEach((area, b) -> sb.append(b.isSelected() ? area + " " : ""));
        return sb.append(editor.isSelected() ? "EDITOR_ONLY" : "").toString().trim();
    }
}
