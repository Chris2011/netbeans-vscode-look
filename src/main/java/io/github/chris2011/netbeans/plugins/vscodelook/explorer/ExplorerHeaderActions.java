package io.github.chris2011.netbeans.plugins.vscodelook.explorer;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.HeaderActions;
import java.util.ArrayList;
import java.util.List;

/**
 * Header actions of the explorer sections (SPEC.md 2j), after VS Code's explorer: Projects has New Project, Open
 * Project, New Window and Collapse All as buttons; its "..." menu sorts the projects (also in Files), opens recent projects and
 * project groups and closes all projects.
 */
public final class ExplorerHeaderActions {

    /**
     * How the Projects and Files sections sort the open projects: name, touched (worked on last first, {@link
     * LastTouched}), type (Maven, Gradle, Ant, ... then name), path or open (the order they were opened).
     */
    public static final String SORT = "explorer.projects.sort";

    private ExplorerHeaderActions() {
    }

    public static void register() {
        HeaderActions.register("explorer.projects", () -> new HeaderActions(HeaderActions.present(
                HeaderActions.withIcon(HeaderActions.layer("org-netbeans-modules-project-ui-NewProject", "New Project...",
                        null), "add"),
                HeaderActions.withIcon(HeaderActions.layer("io-github-chris2011-netbeans-plugins-vscodelook-OpenProjectAction",
                        "Open Project...", null), "openProject"),
                HeaderActions.withIcon(newWindow(), "new-window"),
                HeaderActions.collapseAll()), ExplorerHeaderActions::projectsMenu));
        HeaderActions.register("explorer.groups", scope -> new HeaderActions(List.of(
                HeaderActions.action("New Group...", "add", () -> io.github.chris2011.netbeans.plugins.vscodelook.groups.GroupPanel.show(
                        scope, null, List.of())),
                HeaderActions.collapseAll()), null));
        HeaderActions.register("explorer.files", () -> new HeaderActions(List.of(HeaderActions.collapseAll()),
                () -> List.of(sortMenu())));
    }

    private static javax.swing.Action newWindow() {
        return HeaderActions.layer("io-github-chris2011-netbeans-plugins-vscodelook-NewWindowAction", "New Window (without projects)", null);
    }

    private static List<Object> projectsMenu() {
        List<Object> items = new ArrayList<>();
        items.add(sortMenu());
        items.add(HeaderActions.SEPARATOR);
        items.add(HeaderActions.layer("io-github-chris2011-netbeans-plugins-vscodelook-OpenRecentProjectAction", null, null));
        items.add(HeaderActions.layer("org-netbeans-modules-project-ui-groups-GroupsMenu", null, null));
        items.add(HeaderActions.SEPARATOR);
        items.add(HeaderActions.layer("org-netbeans-modules-project-ui-actions-CloseAllProjectsAction", "Close All Projects",
                null));
        return items;
    }

    private static Object sortMenu() {
        return HeaderActions.sortBy(sort(), new String[] {"name", "touched", "type", "path", "open"},
                new String[] {"Name", "Last Touched", "Project Type", "Path", "Open Order"}, v -> Settings.prefs().put(SORT, v));
    }

    static String sort() {
        return Settings.prefs().get(SORT, "name");
    }
}
