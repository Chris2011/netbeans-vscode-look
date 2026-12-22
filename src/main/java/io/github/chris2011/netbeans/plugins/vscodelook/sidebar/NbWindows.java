package io.github.chris2011.netbeans.plugins.vscodelook.sidebar;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Windows;
import io.github.chris2011.netbeans.plugins.vscodelook.explorer.Reveal;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;

import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.SwingUtilities;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/**
 * The NetBeans windows the side bar replaces (SPEC.md 2.1). While the plugin is active they stay closed, so there is
 * no second explorer area at the left: open ones are closed on start, and when something opens one later, our section
 * shows instead (the menu entries and Ctrl+1, 2, 3, 5 go there directly, see {@link Reveal}). Uninstall/deactivation opens
 * the ones that were open again.
 */
public final class NbWindows {

    public static final String[] REPLACED = {"projectTabLogical_tc", "projectTab_tc", "favorites", "services", "navigatorTC"};
    /** Our section for each of them. */
    private static final List<String> SECTIONS = List.of(Reveal.PROJECTS, Reveal.FILES, Reveal.FAVORITES, Reveal.SERVICES,
            Reveal.NAVIGATOR);
    private static final String CLOSED = "closedNbWindows";

    private static final PropertyChangeListener REDIRECT = e -> {
        if (TopComponent.Registry.PROP_TC_OPENED.equals(e.getPropertyName()) && e.getNewValue() instanceof TopComponent) {
            TopComponent tc = (TopComponent) e.getNewValue();
            String id = WindowManager.getDefault().findTopComponentID(tc);
            if (Arrays.asList(REPLACED).contains(id)) {
                SwingUtilities.invokeLater(() -> {
                    // NetBeans opens its Navigator with the first project: nobody asked for it then
                    boolean wanted = !"navigatorTC".equals(id) || TopComponent.getRegistry().getActivated() == tc;
                    tc.close();
                    remember(List.of(id));
                    if (!wanted) {
                        return;
                    }
                    Reveal.section(SECTIONS.get(Arrays.asList(REPLACED).indexOf(id)));
                });
            } else {
                SwingUtilities.invokeLater(() -> { // no second column at the left: into the side bar column
                    if (tc.isOpened() && SideBarWindows.inLeftColumn(tc)) {
                        SideBarWindows.adopt(tc);
                        if (TopComponent.getRegistry().getActivated() == tc && !Settings.multipleViews()) {
                            SideBarWindows.closeOthers(tc); // one at a time, as with the icons of the activity bar
                        }
                    }
                });
            }
        }
    };

    private NbWindows() {
    }

    /** Closes the replaced windows (remembering the open ones) and keeps them closed until {@link #restore()}. */
    public static void replace() {
        List<String> closed = new ArrayList<>();
        for (String id : REPLACED) {
            TopComponent tc = Windows.opened(id);
            if (tc != null) {
                closed.add(id);
                tc.close();
            }
        }
        if (!closed.isEmpty()) {
            remember(closed);
            SideBar.show("explorer", false);
        }
        for (TopComponent tc : TopComponent.getRegistry().getOpened()) {
            if (SideBarWindows.inLeftColumn(tc)) {
                SideBarWindows.adopt(tc);
            }
        }
        TopComponent.getRegistry().removePropertyChangeListener(REDIRECT);
        TopComponent.getRegistry().addPropertyChangeListener(REDIRECT);
    }

    /** Opens the windows closed by {@link #replace()} again and forgets them. */
    public static void restore() {
        TopComponent.getRegistry().removePropertyChangeListener(REDIRECT);
        for (String id : remembered()) {
            TopComponent tc = Windows.finder.apply(id);
            if (tc != null) {
                tc.open();
            }
        }
        Settings.prefs().remove(CLOSED);
    }

    private static void remember(List<String> ids) {
        List<String> all = new ArrayList<>(remembered());
        ids.stream().filter(id -> !all.contains(id)).forEach(all::add);
        Settings.prefs().put(CLOSED, String.join(",", all));
    }

    public static List<String> remembered() {
        String value = Settings.prefs().get(CLOSED, "");
        return value.isEmpty() ? List.of() : List.of(value.split(","));
    }
}
