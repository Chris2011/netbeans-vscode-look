package io.github.chris2011.netbeans.plugins.vscodelook.common;

import io.github.chris2011.netbeans.plugins.vscodelook.theme.LookRefresh;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JTree;

/**
 * The gaps of the side bar, the same in every view (SPEC.md 2z): the carets of the top level of a tree stand under the
 * chevron of its section header, and the first header has room below the tab of the view.
 */
public final class Spacing {

    /** From the left edge to a section header's chevron. */
    public static final int HEADER_LEFT = 6;
    /** What a tree moves to the right so its carets stand under the header's chevron. */
    static final int TREE_LEFT = 10;
    /** Above the first section, below the tab. */
    static final int TOP = 4;

    private Spacing() {
    }

    /** The carets of the top level under the header's chevron; follows the zoom. */
    public static void tree(JTree tree) {
        LookRefresh.with(tree, () -> tree.setBorder(BorderFactory.createEmptyBorder(0, Zoom.scale(TREE_LEFT), 0, 0)));
    }

    /** Room above the first section of a view; follows the zoom. */
    public static void top(JComponent sections) {
        LookRefresh.with(sections, () -> sections.setBorder(BorderFactory.createEmptyBorder(Zoom.scale(TOP), 0, 0, 0)));
    }
}
