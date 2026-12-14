package io.github.chris2011.netbeans.plugins.vscodelook.common;

import java.util.function.Function;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/** Finding NetBeans windows by id. */
public final class Windows {

    /** Window by id (created when registered but not yet open). Replaced by tests. */
    public static Function<String, TopComponent> finder = id -> WindowManager.getDefault().findTopComponent(id);

    private Windows() {
    }

    /** The opened window with this id, without creating it. */
    public static TopComponent opened(String id) {
        if (id == null) {
            return null;
        }
        for (TopComponent tc : TopComponent.getRegistry().getOpened()) {
            if (id.equals(WindowManager.getDefault().findTopComponentID(tc))) {
                return tc;
            }
        }
        return null;
    }
}
