package io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import java.awt.Cursor;
import java.awt.Font;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.UIManager;

/** Header row of a side bar section: chevron + upper-case title, theme colors (follows a light/dark switch). */
public final class SectionHeader extends JLabel {

    /** Open (chevron down) or closed (chevron right), the chevron centered on the capital letters of the title. */
    public void chevron(boolean expanded) {
        this.expanded = expanded;
        hover(this == hovered);
        javax.swing.Icon icon = io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons.text(
                expanded ? "chevron-down" : "chevron-right", 18);
        setIcon(new javax.swing.Icon() {
            @Override
            public void paintIcon(java.awt.Component c, java.awt.Graphics g, int x, int y) {
                java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
                g2.translate(0, capsOffset());
                icon.paintIcon(c, g2, x, y);
                g2.dispose();
            }

            @Override
            public int getIconWidth() {
                return icon.getIconWidth();
            }

            @Override
            public int getIconHeight() {
                return icon.getIconHeight();
            }
        });
    }

    /**
     * The label centers icon and text box; upper-case letters sit above the text box's middle (the descent is
     * below them). Moves the chevron by that difference so it lines up with the capitals.
     */
    private double capsOffset() {
        java.awt.FontMetrics fm = getFontMetrics(getFont());
        return (fm.getAscent() - fm.getDescent() - capsHeight(fm)) / 2.0;
    }

    private int capsHeight(java.awt.FontMetrics fm) {
        return (int) Math.round(getFont().createGlyphVector(fm.getFontRenderContext(), "H").getVisualBounds().getHeight());
    }

    /** Room above and below the capital letters. */
    private static final int PAD = 8;

    /**
     * Insets that put the capitals exactly in the middle between the divider line and the bottom edge: the label
     * centers the text box, whose free room above (accents) and below (descenders) the capitals differs.
     */
    private void pad() {
        java.awt.FontMetrics fm = getFontMetrics(getFont());
        int above = fm.getAscent() - capsHeight(fm);
        setBorder(BorderFactory.createEmptyBorder(Math.max(0, (divider ? 1 : 0) + PAD - above), 6,
                Math.max(0, PAD - fm.getDescent() - fm.getLeading()),
                6 + (actions.isVisible() ? actions.getPreferredSize().width : 0))); // the title ends before the buttons
    }

    /** Action buttons on the right; shown while the mouse is over the open section (VS Code: view title actions). */
    private final javax.swing.JPanel actions = new javax.swing.JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 0, 0));
    private boolean hasActions;
    private boolean expanded = true;

    public SectionHeader() {
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setOpaque(true);
        setIconTextGap(4);
        setLayout(null); // see doLayout: the buttons use the full height, the border is for the text
        actions.setOpaque(false);
        actions.setVisible(false);
        add(actions);
        pad();
        installHover();
    }

    /** A line on top: the edge to the section above (not on the first). */
    private boolean divider;

    void setDivider(boolean divider) {
        this.divider = divider;
        pad();
    }

    @Override
    protected void paintComponent(java.awt.Graphics g) {
        super.paintComponent(g);
        if (divider) {
            g.setColor(Colors.color("SideBarSectionHeader.border", "#2B2B2B", "#E5E5E5"));
            g.fillRect(0, 0, getWidth(), 1);
        }
    }

    @Override
    public void doLayout() {
        java.awt.Dimension d = actions.getPreferredSize();
        actions.setBounds(getWidth() - d.width - 4, (getHeight() - d.height) / 2, d.width, d.height);
    }

    /** Puts the section's actions into the header: icon buttons, then "..." with the menu. */
    void setActions(HeaderActions a) {
        actions.removeAll();
        for (javax.swing.Action action : a.inline) {
            javax.swing.JButton b = button(HeaderActions.icon(action), String.valueOf(action.getValue(javax.swing.Action.NAME)));
            b.addActionListener(action);
            b.setEnabled(action.isEnabled());
            action.addPropertyChangeListener(e -> { // toggles change their icon and name
                b.setIcon(HeaderActions.icon(action));
                b.setToolTipText(String.valueOf(action.getValue(javax.swing.Action.NAME)));
                b.setEnabled(action.isEnabled());
            });
            actions.add(b);
        }
        if (a.more != null) {
            javax.swing.JButton more = button(io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons.text("more", 16),
                    "More Actions...");
            more.addActionListener(e -> {
                javax.swing.JPopupMenu menu = new javax.swing.JPopupMenu();
                HeaderActions.fill(menu, a.more.get());
                if (menu.getComponentCount() > 0) {
                    menu.show(more, more.getWidth() - menu.getPreferredSize().width, more.getHeight());
                }
            });
            actions.add(more);
        }
        hasActions = actions.getComponentCount() > 0;
        hover(this == hovered);
    }

    private static javax.swing.JButton button(javax.swing.Icon icon, String tip) {
        javax.swing.JButton b = new javax.swing.JButton(icon);
        b.setToolTipText(tip);
        b.setFocusable(false);
        b.putClientProperty("JButton.buttonType", "toolBarButton");
        b.setMargin(new java.awt.Insets(1, 3, 1, 3));
        b.setCursor(Cursor.getDefaultCursor());
        b.getAccessibleContext().setAccessibleName(tip);
        return b;
    }

    /** Actions shown: mouse over the section and the section open (like VS Code). */
    private void hover(boolean over) {
        boolean show = over && hasActions && expanded;
        if (show != actions.isVisible()) {
            actions.setVisible(show);
            pad();
            revalidate();
            repaint();
        }
    }

    /** Buttons of the header (tests). */
    java.util.List<javax.swing.JButton> actionButtons() {
        java.util.List<javax.swing.JButton> out = new java.util.ArrayList<>();
        for (java.awt.Component c : actions.getComponents()) {
            out.add((javax.swing.JButton) c);
        }
        return out;
    }

    boolean actionsShown() {
        return actions.isVisible();
    }

    // ---- hover: one listener for all headers ---------------------------------------------------------

    private static SectionHeader hovered;
    private static java.awt.event.AWTEventListener hoverListener;

    /** Mouse over a section (header or content): that header shows its actions, the previous one hides them. */
    private static void installHover() {
        if (hoverListener != null) {
            return;
        }
        hoverListener = e -> {
            int id = e.getID();
            if (id != java.awt.event.MouseEvent.MOUSE_MOVED && id != java.awt.event.MouseEvent.MOUSE_ENTERED
                    && id != java.awt.event.MouseEvent.MOUSE_EXITED && id != java.awt.event.MouseEvent.MOUSE_DRAGGED) {
                return;
            }
            java.awt.event.MouseEvent m = (java.awt.event.MouseEvent) e;
            java.awt.Component c = m.getComponent();
            Section s = c instanceof Section ? (Section) c
                    : c == null ? null : (Section) javax.swing.SwingUtilities.getAncestorOfClass(Section.class, c);
            if (s != null && id == java.awt.event.MouseEvent.MOUSE_EXITED
                    && !s.contains(javax.swing.SwingUtilities.convertPoint(c, m.getPoint(), s))) {
                s = null; // left the section (e.g. out of the window)
            }
            setHovered(s == null ? null : s.header);
        };
        java.awt.Toolkit.getDefaultToolkit().addAWTEventListener(hoverListener,
                java.awt.AWTEvent.MOUSE_EVENT_MASK | java.awt.AWTEvent.MOUSE_MOTION_EVENT_MASK);
    }

    static void setHovered(SectionHeader h) {
        if (h != hovered) {
            if (hovered != null) {
                hovered.hover(false);
            }
            hovered = h;
            if (h != null) {
                h.hover(true);
            }
        }
    }

    /** Module uninstalled. */
    public static void uninstallHover() {
        if (hoverListener != null) {
            java.awt.Toolkit.getDefaultToolkit().removeAWTEventListener(hoverListener);
            hoverListener = null;
            hovered = null;
        }
    }

    @Override
    public void updateUI() {
        super.updateUI();
        setBackground(Colors.color("SideBarSectionHeader.background", "#181818", "#F8F8F8"));
        Font base = UIManager.getFont("Label.font");
        if (base != null) {
            setFont(base.deriveFont(Font.BOLD, base.getSize2D() - 2f));
        }
        if (actions != null) { // not in the super constructor
            pad();
        }
    }
}
