package io.github.chris2011.netbeans.plugins.vscodelook.options;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import java.awt.BasicStroke;
import java.awt.AWTEvent;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseWheelEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JLayer;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;
import javax.swing.border.Border;
import javax.swing.border.CompoundBorder;
import javax.swing.border.TitledBorder;
import javax.swing.plaf.LayerUI;

/**
 * What the search of the options dialog found on the shown page: labels, check boxes, buttons, frame titles and tabs
 * with every word of the query. The tab holding the first one is selected, the page scrolls to it, and all are marked
 * with a frame painted over the page (a {@link LayerUI}: the page's own components stay as they are).
 */
final class PageMarks extends LayerUI<JComponent> {

    private List<JComponent> marked = List.of();

    /** Marks what {@code page} shows of {@code query}; nothing for a blank query. Returns the marked components. */
    List<JComponent> mark(Container page, String query) {
        List<JComponent> found = query == null || query.isBlank() ? List.of() : find(page, words(query));
        marked = new ArrayList<>();
        for (JComponent c : found) {
            if (!Boolean.TRUE.equals(c.getClientProperty(TAB))) {
                marked.add(c); // a tab found by its title is shown, not framed as a whole
            }
        }
        if (!found.isEmpty()) {
            reveal(found.get(0));
        }
        return marked;
    }

    /** Client property of a tab's content found by the tab's title. */
    private static final String TAB = "vscodelook.optionsTabFound";

    void clear() {
        marked = List.of();
    }

    static String[] words(String query) {
        return query.toLowerCase(Locale.ROOT).trim().split("\\s+");
    }

    /** The components whose text has every word, in the order of the page. Tabs count with their title. */
    static List<JComponent> find(Container root, String[] words) {
        List<JComponent> out = new ArrayList<>();
        collect(root, words, out);
        return out;
    }

    private static void collect(Container c, String[] words, List<JComponent> out) {
        if (c instanceof JComponent && matches(text((JComponent) c), words)) {
            out.add((JComponent) c);
        }
        if (c instanceof JTabbedPane) {
            JTabbedPane tabs = (JTabbedPane) c;
            for (int i = 0; i < tabs.getTabCount(); i++) {
                Component tab = tabs.getComponentAt(i);
                if (matches(tabs.getTitleAt(i), words) && tab instanceof JComponent) {
                    ((JComponent) tab).putClientProperty(TAB, Boolean.TRUE);
                    out.add((JComponent) tab);
                }
                if (tab instanceof Container) {
                    collect((Container) tab, words, out);
                }
            }
            return;
        }
        for (Component child : c.getComponents()) {
            if (child instanceof Container) {
                collect((Container) child, words, out);
            }
        }
    }

    /** The text a user reads on the component: label, button, or the title of its frame. */
    static String text(JComponent c) {
        String t = c instanceof JLabel ? ((JLabel) c).getText() : c instanceof AbstractButton ? ((AbstractButton) c).getText() : null;
        if (t == null) {
            t = title(c.getBorder());
        }
        return t == null ? null : t.replaceAll("<[^>]*>", " ").replace("&", "");
    }

    private static String title(Border b) {
        if (b instanceof TitledBorder) {
            return ((TitledBorder) b).getTitle();
        }
        if (b instanceof CompoundBorder) {
            String outer = title(((CompoundBorder) b).getOutsideBorder());
            return outer != null ? outer : title(((CompoundBorder) b).getInsideBorder());
        }
        return null;
    }

    static boolean matches(String text, String[] words) {
        if (text == null || text.isBlank()) {
            return false;
        }
        String t = text.toLowerCase(Locale.ROOT);
        for (String w : words) {
            if (!w.isEmpty() && !t.contains(w)) {
                return false;
            }
        }
        return true;
    }

    /** Selects the tabs it is on and scrolls it into view. */
    private static void reveal(JComponent c) {
        Component child = c;
        for (Container p = c.getParent(); p != null; child = p, p = p.getParent()) {
            if (p instanceof JTabbedPane) {
                ((JTabbedPane) p).setSelectedComponent(child);
            }
        }
        SwingUtilities.invokeLater(() -> c.scrollRectToVisible(new Rectangle(0, 0, c.getWidth(), c.getHeight())));
    }

    @Override
    public void installUI(JComponent c) {
        super.installUI(c);
        ((JLayer<?>) c).setLayerEventMask(AWTEvent.MOUSE_WHEEL_EVENT_MASK);
    }

    @Override
    public void uninstallUI(JComponent c) {
        ((JLayer<?>) c).setLayerEventMask(0);
        super.uninstallUI(c);
    }

    /** A scroll pane inside the page with nothing to scroll swallows the wheel: the page around it gets it. */
    @Override
    protected void processMouseWheelEvent(MouseWheelEvent e, JLayer<? extends JComponent> layer) {
        if (e.getComponent() instanceof JScrollPane && e.getComponent() != layer.getView()) {
            JScrollPane inner = (JScrollPane) e.getComponent();
            Container outer = SwingUtilities.getAncestorOfClass(JScrollPane.class, inner);
            if (outer != null && !inner.getVerticalScrollBar().isVisible() && !inner.getHorizontalScrollBar().isVisible()) {
                java.awt.Point p = SwingUtilities.convertPoint(inner, e.getPoint(), outer);
                outer.dispatchEvent(new MouseWheelEvent(outer, e.getID(), e.getWhen(), e.getModifiersEx(), p.x, p.y, e.getXOnScreen(),
                        e.getYOnScreen(), e.getClickCount(), false, e.getScrollType(), e.getScrollAmount(), e.getWheelRotation(),
                        e.getPreciseWheelRotation()));
                e.consume();
            }
        }
    }

    @Override
    public void paint(Graphics g, JComponent layer) {
        super.paint(g, layer);
        if (marked.isEmpty()) {
            return;
        }
        Color accent = Colors.color("Component.focusColor", "#0078D4", "#005FB8");
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setStroke(new BasicStroke(1.5f));
            for (JComponent c : marked) {
                if (!c.isShowing() || !SwingUtilities.isDescendingFrom(c, layer)) {
                    continue;
                }
                Rectangle r = SwingUtilities.convertRectangle(c.getParent(), c.getBounds(), layer);
                Rectangle visible = r.intersection(new Rectangle(0, 0, layer.getWidth(), layer.getHeight()));
                if (visible.isEmpty()) {
                    continue;
                }
                r.grow(3, 2);
                g2.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 40));
                g2.fillRoundRect(r.x, r.y, r.width, r.height, 6, 6);
                g2.setColor(accent);
                g2.drawRoundRect(r.x, r.y, r.width - 1, r.height - 1, 6, 6);
            }
        } finally {
            g2.dispose();
        }
    }

    /** Marked components (tests, E2E). */
    List<JComponent> marked() {
        return marked;
    }
}
