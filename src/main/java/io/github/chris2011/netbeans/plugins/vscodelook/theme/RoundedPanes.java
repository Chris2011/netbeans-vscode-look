package io.github.chris2011.netbeans.plugins.vscodelook.theme;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;

import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.plaf.UIResource;
import org.openide.windows.Mode;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/**
 * Window-system panes as rounded cards with a small gap between them, like VS Code (SPEC.md 1.1). Uses the public
 * UI keys of the NetBeans tab control ({@code TabbedContainer.*.outerBorder}); size and colors come from the theme
 * ({@code VSCodeLook.pane.*}).
 */
public final class RoundedPanes {

    static final String[] OUTER = {
        "TabbedContainer.view.outerBorder", "TabbedContainer.editor.outerBorder", "TabbedContainer.sliding.outerBorder"};

    /** NetBeans' square 1px lines around the content and under the tab row would be double lines in the card. */
    static final String[] CONTENT = {
        "TabbedContainer.view.contentBorder", "TabbedContainer.editor.contentBorder", "TabbedContainer.sliding.contentBorder",
        "TabbedContainer.view.tabsBorder", "TabbedContainer.editor.tabsBorder", "TabbedContainer.sliding.tabsBorder"};

    private RoundedPanes() {
    }

    /** Before the window system builds its panes (module start), or followed by {@link #refresh()}. */
    public static void install() {
        for (String key : OUTER) {
            UIManager.put(key, new CardBorder());
        }
        for (String key : CONTENT) {
            UIManager.put(key, new javax.swing.plaf.BorderUIResource.EmptyBorderUIResource(0, 0, 0, 0));
        }
    }

    /**
     * The editor tabs come from NetBeans' multitabs, whose container does not use the {@code TabbedContainer} keys
     * (it takes {@code Nb.ScrollPane.border}, null under FlatLaf and shared with every scroll pane). So the editor
     * windows' nearest ancestor with a BorderLayout (tab row plus content, above the stack of documents) gets the card;
     * done again whenever windows open or activate. The IDE E2E checks that such a container is found.
     */
    private static final java.beans.PropertyChangeListener EDITORS = e -> {
        if (TopComponent.Registry.PROP_TC_OPENED.equals(e.getPropertyName())
                || TopComponent.Registry.PROP_ACTIVATED.equals(e.getPropertyName())) {
            SwingUtilities.invokeLater(() -> decorateEditors(true));
        }
    };

    /** After the window system is up. */
    public static void installEditors() {
        TopComponent.getRegistry().removePropertyChangeListener(EDITORS);
        TopComponent.getRegistry().addPropertyChangeListener(EDITORS);
        decorateEditors(true);
    }

    private static final String PREVIOUS = "vscodelook.previousBorder";

    /** {@code card} true: card border on the editor containers; false: their previous border back. */
    public static int decorateEditors(boolean card) {
        int count = 0;
        WindowManager wm = WindowManager.getDefault();
        // only windows that are open: Mode.getTopComponents() would create every editor restored from the last
        // session (seconds at startup)
        for (TopComponent tc : TopComponent.getRegistry().getOpened()) {
            Mode mode = wm.findMode(tc);
            if (mode == null || !wm.isEditorMode(mode)) {
                continue;
            }
            for (java.awt.Container p = tc.getParent(); p != null; p = p.getParent()) {
                if (!(p instanceof javax.swing.JComponent)) {
                    continue;
                }
                javax.swing.JComponent c = (javax.swing.JComponent) p;
                if (c.getBorder() instanceof CardBorder) {
                    if (!card) {
                        c.setBorder((Border) c.getClientProperty(PREVIOUS));
                        c.putClientProperty(PREVIOUS, null);
                    }
                    count++;
                    break;
                }
                if (c.getLayout() instanceof java.awt.BorderLayout) {
                    if (card) {
                        c.putClientProperty(PREVIOUS, c.getBorder());
                        c.setBorder(new CardBorder());
                        count++;
                    }
                    break;
                }
            }
        }
        return count;
    }

    public static void uninstall() {
        TopComponent.getRegistry().removePropertyChangeListener(EDITORS);
        decorateEditors(false);
        for (String key : OUTER) {
            UIManager.put(key, null); // back to the look and feel's own border
        }
        for (String key : CONTENT) {
            UIManager.put(key, null);
        }
        refresh();
    }

    static void refresh() {
        Window main = WindowManager.getDefault().getMainWindow();
        if (main != null && main.isDisplayable()) {
            SwingUtilities.updateComponentTreeUI(main);
        }
    }

    /**
     * Gap in the frame color, then a rounded 1px line; the content starts inside the rounding, so it never covers the
     * rounded corners. A {@link UIResource}, so a look-and-feel change may replace it.
     */
    public static final class CardBorder implements Border, UIResource {

        static int gap() {
            return UIManager.getInt("VSCodeLook.pane.gap") > 0 ? UIManager.getInt("VSCodeLook.pane.gap") : 2;
        }

        static int arc() {
            return UIManager.getInt("VSCodeLook.pane.arc") > 0 ? UIManager.getInt("VSCodeLook.pane.arc") : 12;
        }

        /** Distance from the card edge to the content: enough that a content corner stays inside the arc. */
        static int padding() {
            int r = arc() / 2;
            return Math.max(1, (int) Math.ceil(r - r / Math.sqrt(2))) + 1;
        }

        @Override
        public Insets getBorderInsets(Component c) {
            int i = gap() + padding();
            return new Insets(i, i, i, i);
        }

        @Override
        public boolean isBorderOpaque() {
            return true;
        }

        @Override
        public void paintBorder(Component c, Graphics g, int x, int y, int w, int h) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
                int gap = gap();
                int inset = gap + padding();
                Area ring = new Area(new Rectangle2D.Float(x, y, w, h));
                ring.subtract(new Area(new Rectangle2D.Float(x + inset, y + inset, w - 2 * inset, h - 2 * inset)));
                g2.setClip(ring);
                g2.setColor(Colors.color("VSCodeLook.pane.frame", "#181818", "#F8F8F8"));
                g2.fillRect(x, y, w, h);
                RoundRectangle2D card = new RoundRectangle2D.Float(x + gap + .5f, y + gap + .5f,
                        w - 2 * gap - 1, h - 2 * gap - 1, arc(), arc());
                g2.setColor(Colors.color("VSCodeLook.pane.background", "#181818", "#F8F8F8"));
                g2.fill(card);
                g2.setColor(Colors.color("VSCodeLook.pane.border", "#2B2B2B", "#E5E5E5"));
                g2.draw(card);
            } finally {
                g2.dispose();
            }
        }
    }
}
