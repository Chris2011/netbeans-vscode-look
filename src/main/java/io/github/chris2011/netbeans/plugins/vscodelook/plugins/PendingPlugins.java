package io.github.chris2011.netbeans.plugins.vscodelook.plugins;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Plugins disabled, deleted or installed "after the restart" (SPEC.md 2zk). */
public final class PendingPlugins {

    private PendingPlugins() {
    }

    /**
     * NetBeans leaves such changes for its next start and marks them with a file "later". Its launcher then passes over them
     * when the IDE restarts itself: they came only after closing and starting it by hand. Without the mark the restart does
     * them. Call when the IDE exits; without a restart the marks stay, NetBeans would come back after closing it.
     */
    public static void applyOnRestart(File userdir) {
        if (userdir == null || !new File(userdir, "var/restart").exists()) { // written by LifecycleManager.markForRestart
            return;
        }
        for (String later : List.of("update/deactivate/deactivate_later.txt", "update/download/install_later.xml")) {
            try {
                Files.deleteIfExists(new File(userdir, later).toPath());
            } catch (IOException ex) {
                Logger.getLogger(PendingPlugins.class.getName()).log(Level.WARNING, "Changed plugins have to wait: " + later, ex);
            }
        }
    }
}
