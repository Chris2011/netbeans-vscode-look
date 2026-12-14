package io.github.chris2011.netbeans.plugins.vscodelook.plugins;

import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.HeaderActions;
import java.util.List;

/**
 * Header actions of the Plugins sections (SPEC.md 2j), after VS Code's extensions view: Updates checks the update
 * centers again, Installed and Available refresh; "..." installs from a file or opens NetBeans' plugin manager.
 */
public final class PluginsHeaderActions {

    private PluginsHeaderActions() {
    }

    public static void register() {
        HeaderActions.register("plugins.updates", () -> actions(
                HeaderActions.action("Check for Updates", "refresh", () -> PluginsView.instance().reload(true))));
        HeaderActions.register("plugins.installed", () -> actions(
                HeaderActions.action("Refresh", "refresh", () -> PluginsView.instance().reload(false))));
        HeaderActions.register("plugins.available", () -> actions(
                HeaderActions.action("Refresh", "refresh", () -> PluginsView.instance().reload(false))));
    }

    private static HeaderActions actions(javax.swing.Action refresh) {
        return new HeaderActions(List.of(refresh), () -> List.of(
                HeaderActions.action("Install from File...", null, () -> PluginsView.instance().installFromFile()),
                HeaderActions.action("Plugin Manager...", null, PluginsView::openPluginsDialog)));
    }
}
