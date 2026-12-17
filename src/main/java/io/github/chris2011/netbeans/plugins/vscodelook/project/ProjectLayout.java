package io.github.chris2011.netbeans.plugins.vscodelook.project;

import io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.panel.NotificationsView;
import io.github.chris2011.netbeans.plugins.vscodelook.panel.OutputRouter;
import io.github.chris2011.netbeans.plugins.vscodelook.panel.OutputView;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalPanel;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.RoundedPanes;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

/**
 * What is right of the side bar in a project window (SPEC.md 3), as in VS Code: the editors, below them the panel, at
 * the far right a second panel. Output, Terminal and Notifications are this window's own; a tab can be dragged (or
 * moved with its menu) to the other area. NetBeans' floating windows have one area only, the editors; the two others
 * are plain Swing. Without an open file the editor area shows hints instead of a tab.
 */
final class ProjectLayout extends JPanel {

    enum Place { BOTTOM, RIGHT }

    static final String OUTPUT = "output";
    static final String TERMINAL = "terminal";
    static final String NOTIFICATIONS = "notifications";
    private static final String PREF = "projectLayout.";

    /** A view that can be in either area. */
    private static final class Tool {
        final String id;
        final String title;
        final Icon icon;
        final JComponent view;
        Place place;

        Tool(String id, String title, String icon, JComponent view, Place first) {
            this.id = id;
            this.title = title;
            this.icon = ActivityIcons.text(icon, 16);
            this.view = view;
            Place p = first;
            try {
                p = Place.valueOf(Settings.prefs().get(PREF + id, first.name()));
            } catch (IllegalArgumentException ex) {
                // unknown value: where it is at first
            }
            this.place = p;
        }
    }

    final OutputView output = new OutputView(() -> show(OUTPUT));
    final TerminalPanel terminal = new TerminalPanel();
    private final NotificationsView notifications;
    private final Map<String, Tool> tools = new LinkedHashMap<>();
    private final Map<Place, Area> areas = new EnumMap<>(Place.class);
    private final JSplitPane vertical = split(JSplitPane.VERTICAL_SPLIT);
    private final JSplitPane horizontal = split(JSplitPane.HORIZONTAL_SPLIT);
    private final CardLayout cards = new CardLayout();
    private final JPanel editors = new JPanel(cards);
    /** The editor area without files: the shortcuts, or the start page in a window without projects. */
    private final JPanel empty = new JPanel(new java.awt.GridBagLayout());
    private boolean files;
    private boolean start;
    /** Where a dragged tab would go. */
    private Rectangle drop;
    /** Told when an area is shown or hidden (the buttons in the title bar). */
    Runnable changed = () -> { };

    ProjectLayout() {
        super(new BorderLayout());
        setBackground(Colors.color("SideBar.background", "#181818", "#FAFAFD"));
        for (Place p : Place.values()) {
            areas.put(p, new Area(p));
        }
        notifications = new NotificationsView(n -> retitle(NOTIFICATIONS, n == 0 ? "" : "  " + n));
        add(new Tool(OUTPUT, "Output", "list-flat", output, Place.BOTTOM));
        add(new Tool(TERMINAL, "Terminal", "terminal", terminal, Place.BOTTOM));
        add(new Tool(NOTIFICATIONS, "Notifications", "bell", notifications, Place.RIGHT));
        notifications.dispatchCount();
        terminal.setHost(new TerminalPanel.Host() {
            @Override
            public boolean isShown() {
                return ProjectLayout.this.isShown(TERMINAL);
            }

            @Override
            public void show() {
                ProjectLayout.this.show(TERMINAL);
            }

            @Override
            public void hide() {
                if (isShown()) { // the area may show another view
                    setVisible(tools.get(TERMINAL).place, false);
                }
            }
        });

        empty.setBackground(Colors.color("Nb.EmptyEditorArea.background", "#1F1F1F", "#FFFFFF"));
        empty.add(EmptyEditor.hints());
        JPanel card = new JPanel(new BorderLayout());
        card.setOpaque(false);
        card.setBorder(new RoundedPanes.CardBorder());
        card.add(empty);
        editors.setOpaque(false);
        editors.add(card, "empty");
        vertical.setTopComponent(editors);
        vertical.setBottomComponent(areas.get(Place.BOTTOM));
        horizontal.setLeftComponent(vertical);
        horizontal.setRightComponent(areas.get(Place.RIGHT));
        add(horizontal);
        for (Place p : Place.values()) {
            setVisible(p, Settings.prefs().getBoolean(PREF + p.name().toLowerCase() + ".visible", true)
                    && areas.get(p).tabs.getTabCount() > 0);
        }
    }

    private static JSplitPane split(int orientation) {
        JSplitPane s = new JSplitPane(orientation);
        s.setBorder(BorderFactory.createEmptyBorder());
        s.setContinuousLayout(true);
        s.setResizeWeight(1); // a larger window gives its room to the editors
        s.setOpaque(false);
        return s;
    }

    private void add(Tool t) {
        tools.put(t.id, t);
        areas.get(t.place).add(t);
    }

    // ---- editors -------------------------------------------------------------------------------------

    /** NetBeans' component with the editor tabs. */
    void setEditors(Component netbeans) {
        if (editors.getComponentCount() > 1) { // of the project's window before
            editors.remove(1);
        }
        editors.add(netbeans, "files");
        showFiles(files);
    }

    /** The editors, or the hints while no file is open. */
    void showFiles(boolean open) {
        files = open;
        cards.show(editors, open ? "files" : "empty");
    }

    boolean showsFiles() {
        return files;
    }

    /** Without files: the start page (window without projects) or the shortcuts. */
    void showStart(boolean startPage) {
        if (startPage == start && empty.getComponentCount() > 0) {
            return;
        }
        start = startPage;
        empty.removeAll();
        empty.add(startPage ? new StartPage() : EmptyEditor.hints());
        empty.revalidate();
        empty.repaint();
    }

    // ---- areas ---------------------------------------------------------------------------------------

    boolean isVisible(Place p) {
        return areas.get(p).isVisible();
    }

    void toggle(Place p) {
        setVisible(p, !isVisible(p));
    }

    void setVisible(Place p, boolean visible) {
        Area a = areas.get(p);
        JSplitPane split = p == Place.BOTTOM ? vertical : horizontal;
        a.setVisible(visible);
        split.setDividerSize(visible ? 4 : 0);
        if (visible) {
            split.resetToPreferredSizes(); // the area has the size the user gave it last
        }
        Settings.prefs().putBoolean(PREF + p.name().toLowerCase() + ".visible", visible);
        revalidate();
        repaint();
        changed.run();
    }

    /** Brings a view to the front, opening its area. */
    void show(String id) {
        Tool t = tools.get(id);
        if (!isVisible(t.place)) {
            setVisible(t.place, true);
        }
        areas.get(t.place).tabs.setSelectedComponent(t.view);
    }

    boolean isShown(String id) {
        Tool t = tools.get(id);
        return isVisible(t.place) && areas.get(t.place).tabs.getSelectedComponent() == t.view;
    }

    void moveTool(String id, Place to) {
        Tool t = tools.get(id);
        if (t.place == to) {
            return;
        }
        Area from = areas.get(t.place);
        String title = from.tabs.getTitleAt(from.tabs.indexOfComponent(t.view));
        from.tabs.remove(t.view);
        if (from.tabs.getTabCount() == 0) {
            setVisible(t.place, false);
        }
        t.place = to;
        Settings.prefs().put(PREF + id, to.name());
        areas.get(to).add(t);
        areas.get(to).tabs.setTitleAt(areas.get(to).tabs.indexOfComponent(t.view), title);
        show(id);
    }

    private void retitle(String id, String suffix) {
        Tool t = tools.get(id);
        if (t != null) { // not while the views are made
            JTabbedPane tabs = areas.get(t.place).tabs;
            tabs.setTitleAt(tabs.indexOfComponent(t.view), t.title + suffix);
        }
    }

    /** The area at a point of this component; a hidden one at its edge. */
    private Place placeAt(Point p) {
        for (Place each : Place.values()) {
            if (isVisible(each) && area(each).contains(p)) {
                return each;
            }
        }
        return !isVisible(Place.RIGHT) && p.x > getWidth() * 3 / 4 ? Place.RIGHT
                : !isVisible(Place.BOTTOM) && p.y > getHeight() * 2 / 3 ? Place.BOTTOM : null;
    }

    private Rectangle area(Place p) {
        if (isVisible(p)) {
            Area a = areas.get(p);
            return SwingUtilities.convertRectangle(a.getParent(), a.getBounds(), this);
        }
        return p == Place.RIGHT ? new Rectangle(getWidth() * 3 / 4, 0, getWidth() / 4, getHeight())
                : new Rectangle(0, getHeight() * 2 / 3, getWidth(), getHeight() / 3);
    }

    @Override
    public void paint(Graphics g) {
        super.paint(g);
        if (drop != null) {
            Color c = Colors.color("VSCodeLook.dropLine", "#0078D4", "#0069CC");
            g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 60));
            g.fillRect(drop.x, drop.y, drop.width, drop.height);
        }
    }

    /** The window is gone: outputs go on in the main window, the shells end. */
    void dispose() {
        OutputRouter.release(output);
        terminal.killAll();
        notifications.dispose();
    }

    /** Height of the panel, width of the right one (tests, E2E). */
    int[] sizes() {
        return new int[] {areas.get(Place.BOTTOM).getHeight(), areas.get(Place.RIGHT).getWidth()};
    }

    /** Areas with their tabs (E2E): "empty editor; BOTTOM Output, Terminal; RIGHT Notifications". */
    String report() {
        StringBuilder sb = new StringBuilder(files ? "files" : start ? "start page" : "empty editor");
        areas.forEach((p, a) -> {
            List<String> titles = new ArrayList<>();
            for (int i = 0; i < a.tabs.getTabCount(); i++) {
                titles.add(a.tabs.getTitleAt(i).replaceAll("  \\d+$", ""));
            }
            sb.append("; ").append(isVisible(p) ? p : "(" + p + ")").append(' ').append(String.join(", ", titles));
        });
        return sb.toString();
    }

    /** One area: tabs of views, X hides it. */
    private final class Area extends JPanel {
        final Place place;
        final JTabbedPane tabs = new JTabbedPane();
        private final JLabel hint = new JLabel("Drag a tab here", SwingConstants.CENTER);
        private int size;

        Area(Place place) {
            super(new BorderLayout());
            this.place = place;
            size = Settings.prefs().getInt(PREF + place.name().toLowerCase() + ".size", place == Place.BOTTOM ? 260 : 320);
            setOpaque(false);
            setBorder(new RoundedPanes.CardBorder());
            hint.setEnabled(false);
            tabs.putClientProperty("JTabbedPane.tabHeight", 32);
            tabs.putClientProperty("JTabbedPane.tabType", "underlined"); // like NetBeans' window titles in this theme
            tabs.putClientProperty("JTabbedPane.showTabSeparators", false);
            JButton hide = TerminalPanel.button(null, "Hide", () -> ProjectLayout.this.setVisible(place, false));
            hide.setIcon(ActivityIcons.text("close", 16));
            JPanel end = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 2, 2));
            end.setOpaque(false);
            end.add(hide);
            tabs.putClientProperty("JTabbedPane.trailingComponent", end);
            add(hint);
            MouseAdapter mouse = new MouseAdapter() {
                private Tool dragged;

                @Override
                public void mousePressed(MouseEvent e) {
                    int i = tabs.indexAtLocation(e.getX(), e.getY());
                    dragged = i < 0 || !SwingUtilities.isLeftMouseButton(e) ? null : tool(i);
                    popup(e, i);
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    if (dragged != null) {
                        Place to = placeAt(SwingUtilities.convertPoint(tabs, e.getPoint(), ProjectLayout.this));
                        tabs.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
                        drop = to == null || to == place ? null : area(to);
                        ProjectLayout.this.repaint();
                    }
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    Tool t = dragged;
                    dragged = null;
                    tabs.setCursor(Cursor.getDefaultCursor());
                    if (drop != null) {
                        drop = null;
                        ProjectLayout.this.repaint();
                        Place to = placeAt(SwingUtilities.convertPoint(tabs, e.getPoint(), ProjectLayout.this));
                        if (t != null && to != null) {
                            moveTool(t.id, to);
                        }
                        return;
                    }
                    popup(e, tabs.indexAtLocation(e.getX(), e.getY()));
                }

                private void popup(MouseEvent e, int i) {
                    if (e.isPopupTrigger() && i >= 0) {
                        Tool t = tool(i);
                        Place other = place == Place.BOTTOM ? Place.RIGHT : Place.BOTTOM;
                        JPopupMenu menu = new JPopupMenu();
                        JMenuItem to = new JMenuItem(other == Place.RIGHT ? "Move to the Right" : "Move to the Bottom");
                        to.addActionListener(a -> moveTool(t.id, other));
                        menu.add(to);
                        JMenuItem close = new JMenuItem("Hide");
                        close.addActionListener(a -> ProjectLayout.this.setVisible(place, false));
                        menu.add(close);
                        menu.show(tabs, e.getX(), e.getY());
                    }
                }
            };
            tabs.addMouseListener(mouse);
            tabs.addMouseMotionListener(mouse);
            addComponentListener(new ComponentAdapter() {
                @Override
                public void componentResized(ComponentEvent e) {
                    int now = place == Place.BOTTOM ? getHeight() : getWidth();
                    if (isVisible() && now >= 80 && now != size) {
                        size = now;
                        Settings.prefs().putInt(PREF + place.name().toLowerCase() + ".size", size);
                    }
                }
            });
        }

        private Tool tool(int tab) {
            Component c = tabs.getComponentAt(tab);
            return tools.values().stream().filter(t -> t.view == c).findFirst().orElse(null);
        }

        void add(Tool t) {
            tabs.addTab(t.title, t.icon, t.view);
            updateHint();
        }

        private void updateHint() {
            Component now = tabs.getTabCount() == 0 ? hint : tabs;
            if (getComponent(0) != now) {
                removeAll();
                add(now, BorderLayout.CENTER);
                revalidate();
                repaint();
            }
        }

        @Override
        public void setVisible(boolean visible) {
            updateHint();
            super.setVisible(visible);
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(size, size);
        }

        @Override
        public Dimension getMinimumSize() {
            return new Dimension(120, 80);
        }
    }
}
