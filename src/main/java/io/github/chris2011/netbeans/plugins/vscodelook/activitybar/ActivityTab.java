package io.github.chris2011.netbeans.plugins.vscodelook.activitybar;

import io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Graphics;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import static io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar.*;
public final class ActivityTab extends JComponent {
    public final ActivityItem item;
    private final Icon icon;
    private boolean hover;
    private boolean dragged;
    private final Timer hoverTimer;

    public ActivityTab(ActivityItem item) {
        this.item = item;
        this.icon = ActivityIcons.get(item.icon, 24);
        setToolTipText(item.name);
        Dimension size = new Dimension(BAR_SIZE, BAR_SIZE);
        setPreferredSize(size);
        setMaximumSize(size);
        setMinimumSize(size);
        hoverTimer = new Timer(HOVER_DELAY, e -> {
            java.awt.Container bar = SwingUtilities.getAncestorOfClass(ActivityBar.class, this);
            io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBarOverlay.peek(item.viewId,
                    (javax.swing.JComponent) (bar != null ? bar : getParent()));
        });
        hoverTimer.setRepeats(false);
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                hover = true;
                ActivityBar own = (ActivityBar) SwingUtilities.getAncestorOfClass(ActivityBar.class, ActivityTab.this);
                if (item.viewId != null && Settings.hoverOpens() && (own == null || own.host == null)) { // main window
                    hoverTimer.restart();
                }
                repaint();
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hover = false;
                hoverTimer.stop();
                repaint();
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                ActivityBar bar = (ActivityBar) SwingUtilities.getAncestorOfClass(ActivityBar.class, ActivityTab.this);
                if (bar != null && getParent() == bar.top) {
                    dragged = true;
                    hoverTimer.stop();
                    bar.moveTo(ActivityTab.this, SwingUtilities.convertPoint(ActivityTab.this, e.getPoint(), bar.top).y);
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (dragged) {
                    dragged = false;
                    ActivityBar bar = (ActivityBar) SwingUtilities.getAncestorOfClass(ActivityBar.class, ActivityTab.this);
                    Settings.setItemOrder(bar.topOrder());
                }
            }

            @Override
            public void mouseClicked(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e)) {
                    hoverTimer.stop();
                    activate(ActivityTab.this.item, ActivityTab.this);
                }
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        boolean active = isActive(item, this);
        if (active) {
            g2.setColor(Colors.color("ActivityBar.activeBorder", "#0078D4", "#005FB8"));
            g2.fillRect(0, 0, 2, getHeight());
        }
        g2.setColor(active || hover
                ? Colors.color("ActivityBar.foreground", "#D7D7D7", "#1F1F1F")
                : Colors.color("ActivityBar.inactiveForeground", "#868686", "#616161"));
        int ix = (getWidth() - icon.getIconWidth()) / 2;
        int iy = (getHeight() - icon.getIconHeight()) / 2;
        icon.paintIcon(this, g2, ix, iy);
        int count = item.badge == null ? 0 : item.badge.getAsInt();
        if (count > 0) {
            paintBadge(g2, count > 99 ? "99+" : String.valueOf(count), ix + 24, iy + 24);
        }
        g2.dispose();
    }

    private void paintBadge(Graphics2D g2, String text, int right, int bottom) {
        Font base = getFont() != null ? getFont() : UIManager.getFont("Label.font");
        g2.setFont(base.deriveFont(Font.BOLD, 9f));
        FontMetrics fm = g2.getFontMetrics();
        int h = 16;
        int w = Math.max(h, fm.stringWidth(text) + 8);
        int x = right - w + 4;
        int y = bottom - h + 4;
        g2.setColor(Colors.color("ActivityBar.badgeBackground", "#0078D4", "#005FB8"));
        g2.fillRoundRect(x, y, w, h, h, h);
        g2.setColor(Colors.color("ActivityBar.badgeForeground", "#FFFFFF", "#FFFFFF"));
        g2.drawString(text, x + (w - fm.stringWidth(text)) / 2, y + (h + fm.getAscent() - fm.getDescent()) / 2);
    }
}
