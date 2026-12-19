package io.github.chris2011.netbeans.plugins.vscodelook.viewmode;

import java.awt.Window;
import javax.swing.JComponent;

/** A window with viewing modes: the main window ({@link MainWindowView}) or a project window. Only on the EDT. */
public interface ViewWindow {

    enum Area { LEFT, BOTTOM, RIGHT }

    Window window();

    /** Everything but the editor goes, or comes back as it was. False: not possible now (no file open). */
    boolean setEditorOnly(boolean on);

    boolean isEditorOnly();

    void setFullScreen(boolean on);

    boolean isFullScreen();

    /** Holds the editor: gets the margins of the distraction-free mode. Null: none now. */
    JComponent editorHolder();

    /** Shows or hides an area. */
    void toggle(Area area);

    boolean isVisible(Area area);
}
