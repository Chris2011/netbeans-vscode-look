package io.github.chris2011.netbeans.plugins.vscodelook.common;

import java.util.Set;

/** Folders written by tools, not by the user: not searched, not watched, no sign of work in a project. */
public final class GeneratedFolders {

    private static final Set<String> NAMES = Set.of(".git", ".hg", ".svn", "node_modules", "target", "build", "dist", "out",
            ".gradle", ".nb-gradle", ".idea", "__pycache__", ".codegraph", ".metals");

    private GeneratedFolders() {
    }

    public static boolean is(String folderName) {
        return NAMES.contains(folderName);
    }
}
