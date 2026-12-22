package io.github.chris2011.netbeans.plugins.vscodelook.sidebar;

import io.github.chris2011.netbeans.plugins.vscodelook.plugins.PluginsView;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.search.SearchView;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.SectionLayout;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.Sections;
import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JComponent;
import javax.swing.JPanel;

/**
 * The side bar of one window: one view (Explorer, Search, ...) or, with the "several views" option, a stack of them.
 * The main window's {@link SideBar} and every project window have one each, with components of their own over the
 * projects of their window.
 */
public final class ViewStack extends JPanel {

    private final ProjectScope scope;
    /** A view's own content (Search, Plugins, ...), made once. */
    private final Map<String, JComponent> owns = new HashMap<>();
    /** A view with its movable sections; rebuilt when sections move. */
    private final Map<String, JComponent> created = new HashMap<>();
    final List<String> shown = new ArrayList<>();

    public ViewStack(ProjectScope scope) {
        super(new BorderLayout());
        this.scope = scope;
    }

    public List<String> shown() {
        return List.copyOf(shown);
    }

    public boolean isEmpty() {
        return shown.isEmpty();
    }

    public boolean shows(String view) {
        return shown.contains(view);
    }

    /** Shows a view, replacing the others unless several are allowed. False: no such view. */
    public boolean show(String view) {
        if (!SideBar.VIEWS.containsKey(view)) {
            return false;
        }
        if (!Settings.multipleViews()) {
            shown.clear();
        }
        shown.remove(view);
        shown.add(view);
        rebuild();
        return true;
    }

    public void hide(String view) {
        shown.remove(view);
        rebuild();
    }

    void rebuild() {
        shown.removeIf(id -> !SideBar.VIEWS.containsKey(id)); // a view of its own that lost its last section is gone
        removeAll();
        if (shown.size() == 1) {
            add(view(shown.get(0)), BorderLayout.CENTER);
        } else if (shown.size() > 1) {
            Sections stack = new Sections(false);
            for (String id : SideBar.VIEWS.keySet()) { // stable order, like VS Code's view containers
                if (shown.contains(id)) {
                    stack.add(id, SideBar.TITLES.get(id), view(id), true);
                }
            }
            add(stack, BorderLayout.CENTER);
        }
        revalidate();
        repaint();
    }

    /** Title of what is shown: "Explorer", or "Explorer \u00b7 Search". */
    public String title() {
        return String.join(" \u00b7 ", shown.stream().map(SideBar.TITLES::get).toArray(String[]::new));
    }

    JComponent view(String id) {
        JComponent view = created.get(id);
        if (view == null) {
            JComponent own = owns.get(id);
            if (own == null) {
                // the Plugins view belongs to its sections: one per window
                own = "plugins".equals(id) && scope != ProjectScope.MAIN ? PluginsView.of(scope) : SideBar.VIEWS.get(id).get();
                if (own != null) {
                    owns.put(id, own);
                }
            }
            view = SectionLayout.compose(id, SideBar.TITLES.get(id), own, scope);
            created.put(id, view);
        }
        return view;
    }

    /** Sections were dragged: every view with its new sections. */
    public void sectionsMoved() {
        created.clear();
        if (!shown.isEmpty()) {
            rebuild();
        }
    }

    /** Searches {@code text} in the Search view (shown before). */
    public void searchFor(String text) {
        if (owns.get("search") instanceof SearchView) {
            SearchView view = (SearchView) owns.get("search");
            if (text != null) { // null: the text as it is (Find in Projects without a selection)
                view.query.setText(text);
                view.search();
            }
            view.query.selectAll();
            view.query.requestFocusInWindow();
        }
    }

    /** Limits the Search view (shown before) to {@code include}. */
    public void searchIn(String include) {
        if (owns.get("search") instanceof SearchView) {
            ((SearchView) owns.get("search")).searchIn(include);
        }
    }
}
