package io.github.chris2011.netbeans.plugins.vscodelook.palette;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;

import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import javax.swing.JComponent;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ProjectUtils;
import org.netbeans.api.project.ui.OpenProjects;

/**
 * The search box in the middle of the title bar, like VS Code's command center (SPEC.md 2b). Registered in the
 * Menu folder of the layer: the menu bar adds Component instances, so it sits right of the menus and takes the free
 * width; the box itself is drawn centered. A click opens the palette.
 */
public final class PaletteSearchBox extends JComponent {

    private static final int BOX_WIDTH = 520;

    public PaletteSearchBox() {
        setOpaque(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setToolTipText("Search Everywhere (Shift Shift) · Files (Ctrl+P) · Commands (Ctrl+Shift+P)");
        // FlatLaf takes the whole component for a button of the title bar, contains() does not count there
        putClientProperty("JComponent.titleBarCaption", (java.util.function.Function<java.awt.Point, Boolean>) p -> !drawn.contains(p));
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                Palette.open(Palette.Mode.EVERYWHERE, javax.swing.SwingUtilities.getWindowAncestor(PaletteSearchBox.this));
            }
        });
    }

    /** The box as painted last: FlatLaf asks on a thread of Windows, where {@link #box()} could wait for the EDT. */
    private volatile java.awt.Rectangle drawn = new java.awt.Rectangle();

    private final java.beans.PropertyChangeListener projects = e -> repaint();

    @Override
    public void addNotify() { // listen only while shown (the burger menu builds hidden menu bars, too)
        super.addNotify();
        OpenProjects.getDefault().addPropertyChangeListener(projects);
    }

    @Override
    public void removeNotify() {
        OpenProjects.getDefault().removePropertyChangeListener(projects);
        super.removeNotify();
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(4000, io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom.scale(24)); // all the free width of the menu bar; the box is centered in it
    }

    @Override
    public Dimension getMinimumSize() {
        return new Dimension(180, io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom.scale(24));
    }

    @Override
    public Dimension getMaximumSize() {
        return new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE);
    }

    /** The width of the box when there is enough. */
    public static int boxWidth() {
        return io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom.scale(BOX_WIDTH);
    }

    /** The drawn box: centered on the window (as in VS Code) as far as this component's free width allows. */
    public java.awt.Rectangle box() {
        int w = Math.min(boxWidth(), getWidth() - 8);
        int h = Math.min(io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom.scale(24), getHeight() - 4);
        int x = (getWidth() - w) / 2;
        java.awt.Window window = javax.swing.SwingUtilities.getWindowAncestor(this);
        if (window != null) {
            int center = javax.swing.SwingUtilities.convertPoint(window, window.getWidth() / 2, 0, this).x;
            x = Math.max(4, Math.min(getWidth() - w - 4, center - w / 2));
        }
        return new java.awt.Rectangle(x, (getHeight() - h) / 2, w, h);
    }

    /** Only the drawn box takes the mouse; the free width around it stays title bar (drag, double-click). */
    @Override
    public boolean contains(int x, int y) {
        return box().contains(x, y);
    }

    /** The IDE with its version, then "Search" (the title bar itself shows no title). */
    public static String title() {
        return io.github.chris2011.netbeans.plugins.vscodelook.titlebar.WindowTitle.productName() + "  \u2013  Search";
    }

    /** This window's project (main project first) for the tooltip, or null. */
    private String project() {
        Project p = ProjectScope.of(this).mainProject();
        return p == null ? null : ProjectUtils.getInformation(p).getDisplayName();
    }

    @Override
    public String getToolTipText(java.awt.event.MouseEvent e) { // on hover only: the project may change any time
        String p = project();
        return (p == null ? "" : p + "  \u00b7  ") + super.getToolTipText();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        java.awt.Rectangle r = box();
        drawn = r;
        int w = r.width;
        int h = r.height;
        int x = r.x;
        int y = r.y;
        g2.setColor(Colors.color("VSCodeLook.commandCenter.background", "#222222", "#FFFFFF"));
        g2.fillRoundRect(x, y, w, h, 8, 8);
        g2.setColor(Colors.color("VSCodeLook.commandCenter.border", "#3C3C3C", "#D8D8D8"));
        g2.drawRoundRect(x, y, w - 1, h - 1, 8, 8);
        g2.setColor(Colors.color("VSCodeLook.descriptionForeground", "#8C8C8C", "#606060"));
        FontMetrics fm = g2.getFontMetrics(getFont());
        String text = title();
        int icon = io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom.scale(16);
        int tw = fm.stringWidth(text) + icon + 2;
        int tx = x + (w - tw) / 2;
        int cy = y + h / 2;
        io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons.get("search", 16)
                .paintIcon(this, g2, tx - 2, cy - icon / 2); // magnifier in the description color set above
        g2.setFont(getFont());
        g2.drawString(text, tx + icon + 2, cy + fm.getAscent() / 2 - 1);
        g2.dispose();
    }
}
