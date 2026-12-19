package io.github.chris2011.netbeans.plugins.vscodelook.viewmode;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.SettingsRegistry;
import java.awt.event.ActionEvent;
import java.util.Map;
import javax.swing.AbstractAction;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import org.openide.util.actions.Presenter;

/**
 * View › Appearance: viewing modes, areas and options of the look, for the window the user is in. Made by the layer,
 * whose attribute {@code what} names a {@link ViewMode}, a {@link ViewWindow.Area} or an option that is on or off.
 */
public final class ViewModeAction extends AbstractAction implements Presenter.Menu {

    private final String what;
    private final ViewMode mode;
    private final ViewWindow.Area area;

    private ViewModeAction(String what, String title) {
        super(title);
        this.what = what;
        this.mode = value(ViewMode.class, what);
        this.area = value(ViewWindow.Area.class, what);
    }

    /** For the layer ({@code instanceCreate}). */
    public static ViewModeAction create(Map<String, ?> attributes) {
        return new ViewModeAction((String) attributes.get("what"), (String) attributes.get("displayName"));
    }

    private static <E extends Enum<E>> E value(Class<E> type, String name) {
        for (E e : type.getEnumConstants()) {
            if (e.name().equals(name)) {
                return e;
            }
        }
        return null;
    }

    private boolean isOn(ViewWindow view) {
        return mode != null ? ViewModes.current(view) == mode : area != null ? view.isVisible(area)
                : Settings.prefs().getBoolean(what, SettingsRegistry.isOnByDefault(what));
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        ViewWindow view = ViewModes.active();
        if (mode != null) {
            ViewModes.toggle(view, mode);
        } else if (area != null) {
            view.toggle(area);
        } else {
            Settings.prefs().putBoolean(what, !isOn(view));
        }
    }

    @Override
    public JMenuItem getMenuPresenter() {
        JCheckBoxMenuItem item = new JCheckBoxMenuItem(this) {
            @Override
            public void addNotify() { // each time the menu opens
                super.addNotify();
                setSelected(isOn(ViewModes.active()));
            }
        };
        item.setIcon(null);
        return item;
    }

    /** All modes, for a window. */
    static JPopupMenu popup(ViewWindow view) {
        JPopupMenu menu = new JPopupMenu();
        for (ViewMode m : ViewMode.values()) {
            JCheckBoxMenuItem item = new JCheckBoxMenuItem(m.title, ViewModes.current(view) == m);
            item.addActionListener(e -> ViewModes.toggle(view, m));
            menu.add(item);
        }
        return menu;
    }
}
