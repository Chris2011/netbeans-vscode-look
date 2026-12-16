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

    /** The open windows by id; null until first asked, kept up by {@link #REGISTRY}. An editor takes long to tell its id. */
    private static java.util.Map<String, TopComponent> open;
    private static final java.beans.PropertyChangeListener REGISTRY = e -> {
        if (e.getNewValue() instanceof TopComponent) {
            TopComponent tc = (TopComponent) e.getNewValue();
            if (TopComponent.Registry.PROP_TC_OPENED.equals(e.getPropertyName())) {
                remember(tc);
            } else if (TopComponent.Registry.PROP_TC_CLOSED.equals(e.getPropertyName())) {
                forget(tc);
            }
        }
    };

    private static synchronized void remember(TopComponent tc) {
        String id = WindowManager.getDefault().findTopComponentID(tc);
        if (open != null && id != null) {
            open.put(id, tc);
        }
    }

    private static synchronized void forget(TopComponent tc) {
        if (open != null) {
            open.values().removeIf(o -> o == tc);
        }
    }

    /** The opened window with this id, without creating it. */
    public static synchronized TopComponent opened(String id) {
        if (id == null) {
            return null;
        }
        if (open == null) {
            open = new java.util.HashMap<>();
            TopComponent.getRegistry().addPropertyChangeListener(REGISTRY);
            TopComponent.getRegistry().getOpened().forEach(Windows::remember);
        }
        TopComponent tc = open.get(id);
        return tc != null && tc.isOpened() ? tc : null;
    }

    /** Module uninstalled, or another window system (tests). */
    public static synchronized void reset() {
        open = null;
        TopComponent.getRegistry().removePropertyChangeListener(REGISTRY);
    }
}
