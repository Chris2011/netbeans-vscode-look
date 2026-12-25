package io.github.chris2011.netbeans.plugins.vscodelook.plugins;

import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.HeaderActions;
import java.util.List;

/**
 * Header actions of the Plugins sections (SPEC.md 2j), after VS Code's extensions view: Updates checks the update
 * centers again, Installed and Available refresh; "..." sorts, installs from a file or opens NetBeans' plugin manager.
 */
public final class PluginsHeaderActions {

    private PluginsHeaderActions() {
    }

    public static void register() {
        HeaderActions.register("plugins.updates", scope -> actions(scope,
                HeaderActions.action("Check for Updates", "refresh", () -> PluginsView.of(scope).reload(true))));
        HeaderActions.register("plugins.installed", scope -> actions(scope,
                HeaderActions.action("Refresh", "refresh", () -> PluginsView.of(scope).reload(false))));
        HeaderActions.register("plugins.available", scope -> actions(scope,
                HeaderActions.action("Refresh", "refresh", () -> PluginsView.of(scope).reload(false))));
    }

    private static HeaderActions actions(ProjectScope scope, javax.swing.Action refresh) {
        return new HeaderActions(List.of(refresh), () -> List.of(
                PluginsView.sortBy(), HeaderActions.SEPARATOR,
                HeaderActions.action("Install from File...", null, () -> PluginsView.of(scope).installFromFile()),
                HeaderActions.action("Plugin Manager...", null, PluginsView::openPluginsDialog)));
    }
}
