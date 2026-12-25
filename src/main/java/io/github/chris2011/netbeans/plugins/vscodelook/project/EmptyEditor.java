package io.github.chris2011.netbeans.plugins.vscodelook.project;

import org.openide.windows.TopComponent;

/**
 * Keeps a project window open while no file is: NetBeans removes a window without tabs. Not seen itself, the window
 * shows {@link EditorBackground} then ({@link ProjectLayout}); it goes when a file opens and comes back just before the
 * last one closes.
 */
final class EmptyEditor extends TopComponent {

    /** The window (mode name). */
    final String mode;

    EmptyEditor(String mode, String title) {
        this.mode = mode;
        setName(title);
        putClientProperty(PROP_MAXIMIZATION_DISABLED, Boolean.TRUE);
        putClientProperty(PROP_CLOSING_DISABLED, Boolean.TRUE); // Close and Close All would take the window along
    }

    @Override
    public int getPersistenceType() {
        return PERSISTENCE_NEVER; // made again when the window is restored
    }
}
