package io.github.chris2011.netbeans.plugins.vscodelook.viewmode;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Windows;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBarWindows;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.Action;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import org.openide.awt.DynamicMenuContent;
import org.openide.awt.StatusDisplayer;
import org.openide.filesystems.FileUtil;
import org.openide.windows.Mode;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/**
 * The main window's areas and viewing modes, with what NetBeans has: Show Only Editor and Full Screen are its own
 * actions. The side bar column closes and opens; the windows below and at the right are minimized (a window that is
 * closed could lose what it shows, e.g. search results), so their names stay at the edge.
 */
public final class MainWindowView implements ViewWindow {

    public static final MainWindowView INSTANCE = new MainWindowView();
    private static final String EDITOR_ONLY = "Actions/Window/org-netbeans-core-windows-actions-ShowEditorOnlyAction.instance";
    private static final String FULL_SCREEN = "Actions/Window/org-netbeans-core-windows-actions-ToggleFullScreenAction.instance";
    private static final String PREF = "mainLayout.";

    private final PropertyChangeListener windows = e -> ViewModes.fireChange();

    private MainWindowView() {
    }

    @Override
    public Window window() {
        return WindowManager.getDefault().getMainWindow();
    }

    void install() {
        uninstall();
        TopComponent.getRegistry().addPropertyChangeListener(windows);
        ViewModes.fireChange();
    }

    void uninstall() {
        TopComponent.getRegistry().removePropertyChangeListener(windows);
    }

    // ---- areas ----------------------------------------------------------------------------------------

    /** Where a window sits that takes {@code r} of the main window's content; null: in the middle. */
    static Area areaOf(Rectangle r, int width, int height) {
        if (r.y > height * 0.35 && r.width >= r.height && r.x < width * 0.6) {
            return Area.BOTTOM;
        }
        double center = r.getCenterX() / width;
        return center > 0.6 ? Area.RIGHT : center < 0.4 ? Area.LEFT : r.y > height * 0.35 ? Area.BOTTOM : null;
    }

    /** The windows open in an area, not the minimized ones; the one in front first. */
    private static List<TopComponent> open(Area area) {
        WindowManager wm = WindowManager.getDefault();
        java.awt.Container content = ((JFrame) wm.getMainWindow()).getContentPane();
        List<TopComponent> out = new ArrayList<>();
        for (Mode m : wm.getModes()) {
            TopComponent front = m.getSelectedTopComponent();
            if (wm.isEditorMode(m) || front == null || !SwingUtilities.isDescendingFrom(front, content)
                    || wm.isTopComponentMinimized(front)) {
                continue;
            }
            Area at = m.getName().equals(SideBarWindows.MODE) || SideBarWindows.inLeftColumn(front) ? Area.LEFT
                    : areaOf(SwingUtilities.convertRectangle(front.getParent(), front.getBounds(), content),
                            content.getWidth(), content.getHeight());
            if (at == area) {
                out.add(front);
                for (TopComponent tc : wm.getOpenedTopComponents(m)) {
                    if (tc != front) {
                        out.add(tc);
                    }
                }
            }
        }
        return out;
    }

    @Override
    public boolean isVisible(Area area) {
        return !isEditorOnly() && !open(area).isEmpty();
    }

    @Override
    public void toggle(Area area) {
        if (isEditorOnly()) {
            ViewModes.set(this, null);
            return;
        }
        List<TopComponent> open = open(area);
        if (!open.isEmpty()) {
            hide(area, open);
        } else {
            show(area);
        }
        SwingUtilities.invokeLater(ViewModes::fireChange);
    }

    private static void hide(Area area, List<TopComponent> open) {
        List<String> ids = new ArrayList<>();
        for (TopComponent tc : open) {
            ids.add(WindowManager.getDefault().findTopComponentID(tc));
            if (tc instanceof SideBar) {
                Settings.prefs().put(PREF + "views", String.join(",", ((SideBar) tc).shownViews()));
            }
        }
        Settings.prefs().put(PREF + area, String.join(",", ids)); // also after a restart
        for (TopComponent tc : open) {
            if (area == Area.LEFT) {
                tc.close();
            } else {
                WindowManager.getDefault().setTopComponentMinimized(tc, true);
            }
        }
    }

    private static void show(Area area) {
        WindowManager wm = WindowManager.getDefault();
        String remembered = Settings.prefs().get(PREF + area, "");
        List<TopComponent> back = new ArrayList<>();
        for (String id : remembered.split(",")) {
            TopComponent tc = id.isEmpty() || id.equals(SideBar.ID) ? null
                    : area == Area.LEFT ? Windows.finder.apply(id) : Windows.opened(id);
            if (tc != null && (area == Area.LEFT || wm.isTopComponentMinimized(tc))) {
                back.add(tc);
            }
        }
        if (area == Area.LEFT) {
            back.forEach(TopComponent::open);
            if (back.isEmpty() || remembered.contains(SideBar.ID)) {
                for (String view : Arrays.asList(Settings.prefs().get(PREF + "views", "explorer").split(","))) {
                    SideBar.show(view, false);
                }
            }
            return;
        }
        if (back.isEmpty() && area == Area.BOTTOM) {
            TopComponent output = Windows.finder.apply("output");
            if (output != null) {
                output.open();
                back.add(output);
            }
        }
        for (TopComponent tc : back) {
            wm.setTopComponentMinimized(tc, false);
        }
        if (back.isEmpty()) {
            StatusDisplayer.getDefault().setStatusText("No window is open at the right");
        } else {
            back.get(0).requestVisible(); // the one in front before
        }
    }

    // ---- modes ----------------------------------------------------------------------------------------

    private static Action action(String path) {
        return FileUtil.getConfigObject(path, Action.class);
    }

    /** NetBeans tells the state of its mode with the check mark of its menu item. */
    private static boolean isOn(String path) {
        Action a = action(path);
        if (a instanceof DynamicMenuContent) {
            for (JComponent c : ((DynamicMenuContent) a).getMenuPresenters()) {
                if (c instanceof JCheckBoxMenuItem) {
                    return ((JCheckBoxMenuItem) c).isSelected();
                }
            }
        }
        return false;
    }

    private static void press(String path, Object source) {
        Action a = action(path);
        if (a != null) {
            a.actionPerformed(new ActionEvent(source, ActionEvent.ACTION_PERFORMED, ""));
        }
    }

    @Override
    public boolean isEditorOnly() {
        return isOn(EDITOR_ONLY);
    }

    @Override
    public boolean setEditorOnly(boolean on) {
        if (isEditorOnly() == on) {
            return true;
        }
        if (on) { // NetBeans shows the active window, which must be an editor of this window
            WindowManager wm = WindowManager.getDefault();
            TopComponent now = TopComponent.getRegistry().getActivated();
            if (now == null || !wm.isEditorTopComponent(now) || SwingUtilities.getWindowAncestor(now) != window()) {
                for (Mode m : wm.getModes()) {
                    TopComponent tc = m.getSelectedTopComponent();
                    if (wm.isEditorMode(m) && !ProjectWindows.windows().containsKey(m.getName()) && tc != null && tc.isOpened()
                            && SwingUtilities.getWindowAncestor(tc) == window()) {
                        tc.requestActive();
                        break;
                    }
                }
            }
        }
        press(EDITOR_ONLY, window());
        return isEditorOnly() == on;
    }

    @Override
    public boolean isFullScreen() {
        return isOn(FULL_SCREEN);
    }

    @Override
    public void setFullScreen(boolean on) {
        if (isFullScreen() != on) {
            press(FULL_SCREEN, window());
        }
    }

    @Override
    public JComponent editorHolder() { // NetBeans puts the editor into a content pane of its own
        return isEditorOnly() ? (JComponent) ((JFrame) window()).getContentPane() : null;
    }
}
