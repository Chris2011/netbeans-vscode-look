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
                java.awt.geom.AffineTransform at = g2.getTransform();
                double size = getIconHeight() * at.getScaleY();
                double top = Math.round(capitals(g2, painted)[0] - size / 2); // its middle on the capitals' middle
                g2.translate(0, (top - at.getTranslateY()) / at.getScaleY() - y);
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

    /** Free rows above and below the capital letters. */
    private static final int PAD = 8;
    /** Transform of the header's own coordinates while it is painted: the chevron is painted with a moved one. */
    private transient java.awt.geom.AffineTransform painted;
    /** Height of the capitals in pixels of the screen, for this font and scale. */
    private int caps;
    private Font measured;
    private transient java.awt.font.FontRenderContext measuredIn;

    /**
     * The capitals in pixels of the screen: their middle and their baseline, with as much room above them (below the
     * divider) as below. In the header's own coordinates they would be off by up to two pixels on a scaled display.
     */
    private double[] capitals(java.awt.Graphics2D g, java.awt.geom.AffineTransform at) {
        long top = Math.round(at.getTranslateY() + (divider ? 1 : 0) * at.getScaleY());
        long bottom = Math.round(at.getTranslateY() + getHeight() * at.getScaleY());
        java.awt.font.FontRenderContext frc = new java.awt.font.FontRenderContext(
                java.awt.geom.AffineTransform.getScaleInstance(at.getScaleX(), at.getScaleY()),
                g.getFontRenderContext().getAntiAliasingHint(), g.getFontRenderContext().getFractionalMetricsHint());
        if (getFont() != measured || !frc.equals(measuredIn)) {
            measured = getFont();
            measuredIn = frc;
            caps = measured.createGlyphVector(frc, "H").getPixelBounds(null, 0, 0).height;
        }
        long first = top + (bottom - top - caps) / 2;
        return new double[] {first + caps / 2.0, first + caps};
    }

    private int capsHeight() {
        java.awt.FontMetrics fm = getFontMetrics(getFont());
        return (int) Math.round(getFont().createGlyphVector(fm.getFontRenderContext(), "H").getVisualBounds().getHeight());
    }

    @Override
    public java.awt.Dimension getPreferredSize() {
        return new java.awt.Dimension(super.getPreferredSize().width, (divider ? 1 : 0) + PAD + capsHeight() + PAD);
    }

    private void pad() {
        setBorder(BorderFactory.createEmptyBorder(0, io.github.chris2011.netbeans.plugins.vscodelook.common.Spacing.HEADER_LEFT, 0,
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
        g.setColor(getBackground());
        g.fillRect(0, 0, getWidth(), getHeight());
        java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
        painted = g2.getTransform();
        // the label puts the text box in the middle; moved so that its capitals are there
        g2.translate(0, (capitals(g2, painted)[1] - painted.getTranslateY()) / painted.getScaleY()
                - getBaseline(getWidth(), getHeight()));
        getUI().paint(g2, this);
        g2.dispose();
        if (divider) {
            g.setColor(Colors.color("SideBarSectionHeader.border", "#2B2B2B", "#E4E5E6"));
            g.fillRect(0, 0, getWidth(), 1);
        }
    }

    @Override
    public void doLayout() {
        java.awt.Dimension d = actions.getPreferredSize();
        actions.setBounds(getWidth() - d.width - 4, (getHeight() + (divider ? 1 : 0) - d.height) / 2, d.width, d.height);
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
        setBackground(Colors.color("SideBarSectionHeader.background", "#181818", "#FAFAFD"));
        Font base = UIManager.getFont("Label.font");
        if (base != null) {
            setFont(base.deriveFont(Font.BOLD, base.getSize2D() - 2f));
        }
        if (actions != null) { // not in the super constructor
            pad();
        }
    }
}
