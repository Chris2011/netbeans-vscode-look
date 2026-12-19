package io.github.chris2011.netbeans.plugins.vscodelook.viewmode;

/** IntelliJ's viewing modes and what each is made of. */
public enum ViewMode {
    /** NetBeans: Show Only Editor. */
    EDITOR_ONLY("Editor Only", true, false, false, false),
    /** Only the editor, its text in the middle. */
    DISTRACTION_FREE("Distraction-Free Mode", true, false, true, false),
    /** NetBeans: Full Screen. */
    FULL_SCREEN("Full Screen", false, true, false, false),
    /** Distraction-free and full screen. */
    ZEN("Zen Mode", true, true, true, false),
    /** Only the editor on the full screen, in a large font. */
    PRESENTATION("Presentation Mode", true, true, false, true);

    public final String title;
    final boolean editor;
    final boolean full;
    final boolean centered;
    final boolean large;

    ViewMode(String title, boolean editor, boolean full, boolean centered, boolean large) {
        this.title = title;
        this.editor = editor;
        this.full = full;
        this.centered = centered;
        this.large = large;
    }
}
