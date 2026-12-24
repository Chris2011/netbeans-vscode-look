package io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;

import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.JComponent;
import javax.swing.JPanel;

/**
 * Vertical stack of collapsible sections, like the views of a VS Code side bar container:
 * a header row (chevron + upper-case title) per section; expanded sections share the height.
 * The top edge of a header is a sash: dragging it gives the open section above more or less room than the one
 * below (sizes are kept per section). Collapsed sections are just their header; the last open section takes the
 * rest, so collapsing never leaves a gap between headers.
 */
public final class Sections extends JPanel {

    private final boolean remember;
    /** The side bar view this stack shows, or null: then its sections cannot be dragged here. */
    public final String view;

    /** @param remember store the expanded state of each section in the preferences */
    public Sections(boolean remember) {
        this(remember, null);
    }

    public Sections(boolean remember, String view) {
        this.remember = remember;
        this.view = view;
        setLayout(new StackLayout());
        io.github.chris2011.netbeans.plugins.vscodelook.common.Spacing.top(this);
    }

    /** Preference key of the local order (sections only reordered inside this stack), or null. */
    String localOrder;

    /**
     * Sections of this stack can be dragged up and down inside it; the order is saved under {@code prefKey} and kept
     * when the stack is filled again (Source Control and Plugins rebuild their sections on every refresh).
     */
    public Sections localOrder(String prefKey) {
        localOrder = prefKey;
        return this;
    }

    /** Leading sections that are not movable (a view's own content): drops go after them. */
    private int fixedCount() {
        if (localOrder != null) {
            return 0;
        }
        int n = 0;
        while (n < getComponentCount() && !SectionLayout.isMovable(((Section) getComponent(n)).key)) {
            n++;
        }
        return n;
    }

    /** Drop position for a point at height {@code y}: index among the movable sections. */
    int movableIndexAt(int y) {
        int fixed = fixedCount();
        int i = fixed;
        while (i < getComponentCount() && y > getComponent(i).getY() + getComponent(i).getHeight() / 2) {
            i++;
        }
        return i - fixed;
    }

    /** Height of the insertion line for a movable index. */
    int lineY(int movableIndex) {
        int i = fixedCount() + movableIndex;
        if (i < getComponentCount()) {
            return getComponent(i).getY();
        }
        return getComponentCount() == 0 ? 0 : getComponent(getComponentCount() - 1).getY()
                + getComponent(getComponentCount() - 1).getHeight();
    }

    public Section add(String key, String title, JComponent content, boolean expandedByDefault) {
        boolean expanded = remember ? Settings.expanded(key, expandedByDefault) : expandedByDefault;
        Section section = new Section(key, title, content, expanded);
        if (remember) {
            section.size = Settings.prefs().getInt(SIZE + key, -1);
        }
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (resized) {
                    resized = false;
                    return;
                }
                if (getComponentCount() > 1) {
                    setExpanded(section, !section.expanded);
                }
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                section.header.setCursor(Cursor.getPredefinedCursor(onSash(section, e.getY())
                        ? Cursor.N_RESIZE_CURSOR : getComponentCount() > 1 ? Cursor.HAND_CURSOR : Cursor.MOVE_CURSOR));
            }

            @Override
            public void mousePressed(MouseEvent e) {
                if (onSash(section, e.getY())) {
                    startResize(section, e);
                }
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                resize(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                endResize();
            }
        };
        section.header.addMouseListener(mouse);
        section.header.addMouseMotionListener(mouse);
        MouseAdapter edge = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                startResize(sashBelow(section), e);
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                resize(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                endResize();
            }
        };
        section.edge.addMouseListener(edge);
        section.edge.addMouseMotionListener(edge);
        if (localOrder != null || view != null && SectionLayout.isMovable(key)) {
            SectionDrag.draggable(section);
        }
        add(section);
        if (localOrder != null) {
            sortBySavedOrder();
        }
        relayout();
        return section;
    }

    private java.util.List<String> savedOrder() {
        String v = Settings.prefs().get(localOrder, "");
        return v.isBlank() ? java.util.List.of() : java.util.Arrays.asList(v.split(","));
    }

    /** Sections named in the saved order first, in that order; the others after them as added. */
    private void sortBySavedOrder() {
        java.util.List<String> order = savedOrder();
        java.util.List<Section> all = new java.util.ArrayList<>();
        for (java.awt.Component c : getComponents()) {
            all.add((Section) c);
        }
        java.util.List<Section> sorted = new java.util.ArrayList<>(all);
        sorted.sort(java.util.Comparator.comparingInt(x -> order.contains(x.key) ? order.indexOf(x.key) : order.size()));
        if (!sorted.equals(all)) {
            removeAll();
            sorted.forEach(this::add);
        }
    }

    /** Local drag and drop: moves the section to {@code index} (position as shown, itself included) and saves. */
    public void moveLocal(String key, int index) {
        java.util.List<Section> all = new java.util.ArrayList<>();
        for (java.awt.Component c : getComponents()) {
            all.add((Section) c);
        }
        Section moved = all.stream().filter(x -> x.key.equals(key)).findFirst().orElse(null);
        if (moved == null) {
            return;
        }
        int from = all.indexOf(moved);
        int at = Math.max(0, Math.min(index, all.size()));
        if (from < at) {
            at--;
        }
        all.remove(moved);
        all.add(Math.min(at, all.size()), moved);
        // keep keys of sections not shown right now (e.g. "Updates" without updates) in the saved order
        java.util.List<String> keys = new java.util.ArrayList<>();
        all.forEach(x -> keys.add(x.key));
        for (String k : savedOrder()) {
            if (!keys.contains(k)) {
                keys.add(k);
            }
        }
        Settings.prefs().put(localOrder, String.join(",", keys));
        removeAll();
        all.forEach(this::add);
        relayout();
    }

    /** Keys of the sections in shown order (tests). */
    public java.util.List<String> keys() {
        java.util.List<String> keys = new java.util.ArrayList<>();
        for (java.awt.Component c : getComponents()) {
            keys.add(((Section) c).key);
        }
        return keys;
    }

    /** A section that keeps its preferred height (e.g. the repository list above the changes). */
    public Section addFixed(String key, String title, JComponent content, boolean expandedByDefault) {
        Section s = add(key, title, content, expandedByDefault);
        s.fill = false;
        relayout();
        return s;
    }

    // ---- sizes -------------------------------------------------------------------------------------

    static final String SIZE = "sectionSize.";
    /** Least height of an open section's content. */
    static final int MIN = 48;
    /** Height of the sash at the top edge of a header: the line and as much below it as there is above ({@link #ABOVE}). */
    static final int SASH = 5;
    /** Height of the sash above the line, over the section there ({@link Section#edge}). */
    static final int ABOVE = 4;

    private Section resizing;
    private int startY;
    private boolean resized;
    private final java.util.Map<Section, Integer> start = new java.util.HashMap<>();

    /** The section being resized (the drag of a header must not start a section drag then). */
    boolean isResizing() {
        return resizing != null;
    }

    private java.util.List<Section> sections() {
        java.util.List<Section> all = new java.util.ArrayList<>();
        for (Component c : getComponents()) {
            all.add((Section) c);
        }
        return all;
    }

    private static boolean open(Section s) {
        return s.content.isVisible();
    }

    /** Open section above {@code s} (null: none) and the open one at or below it. */
    private Section[] around(Section s) {
        java.util.List<Section> all = sections();
        int i = all.indexOf(s);
        Section above = null;
        for (int j = i - 1; j >= 0 && above == null; j--) {
            above = open(all.get(j)) ? all.get(j) : null;
        }
        Section below = null;
        for (int j = i; j < all.size() && below == null; j++) {
            below = open(all.get(j)) ? all.get(j) : null;
        }
        return new Section[] {above, below};
    }

    /** The top edge of {@code s}'s header, when there is an open section on both sides of it. */
    boolean onSash(Section s, int y) {
        if (y >= SASH || !s.header.isVisible()) {
            return false;
        }
        Section[] ab = around(s);
        return ab[0] != null && ab[1] != null;
    }

    /** The section below {@code s} when the edge between them can be dragged, else null. */
    Section sashBelow(Section s) {
        java.util.List<Section> all = sections();
        int next = all.indexOf(s) + 1;
        return next < all.size() && onSash(all.get(next), 0) ? all.get(next) : null;
    }

    private void startResize(Section below, MouseEvent e) {
        resizing = below;
        startY = e.getYOnScreen();
        freeze();
    }

    private void resize(MouseEvent e) {
        if (resizing != null) {
            resizeAt(resizing, e.getYOnScreen() - startY);
        }
    }

    private void endResize() {
        if (resizing != null) {
            resizing = null;
            resized = true;
            javax.swing.SwingUtilities.invokeLater(() -> resized = false); // no click after a resize
            saveSizes();
        }
    }

    /** Sizes as shown now: the start of a resize. */
    private void freeze() {
        start.clear();
        for (Section s : sections()) {
            if (open(s)) {
                s.size = contentHeight(s);
                start.put(s, s.size);
            }
        }
    }

    /** Moves the edge above {@code s} by {@code dy}: the open section above grows, the one below shrinks. */
    void resizeAt(Section s, int dy) {
        Section[] ab = around(s);
        if (ab[0] == null || ab[1] == null || !start.containsKey(ab[0]) || !start.containsKey(ab[1])) {
            return;
        }
        int sum = start.get(ab[0]) + start.get(ab[1]);
        int above = Math.max(MIN, Math.min(sum - MIN, start.get(ab[0]) + dy));
        ab[0].size = above;
        ab[1].size = sum - above;
        revalidate();
        repaint();
    }

    /** Height of an open section's content as laid out (its height without the header). */
    static int contentHeight(Section s) {
        return s.getHeight() - (s.header.isVisible() ? s.header.getPreferredSize().height : 0);
    }

    private void saveSizes() {
        if (remember) {
            for (Section s : sections()) {
                if (s.size > 0) {
                    Settings.prefs().putInt(SIZE + s.key, s.size);
                }
            }
        }
    }

    /**
     * Headers at their height; open sections: a size set by dragging, else a fixed section's preferred height, else
     * an equal share of the rest; the last open section takes what is left over (or gives back what is missing).
     */
    private final class StackLayout implements LayoutManager {
        @Override
        public void addLayoutComponent(String name, Component comp) {
        }

        @Override
        public void removeLayoutComponent(Component comp) {
        }

        @Override
        public Dimension preferredLayoutSize(Container parent) {
            int w = 0;
            int h = 0;
            for (Section s : sections()) {
                Dimension d = s.getPreferredSize();
                w = Math.max(w, d.width);
                h += d.height;
            }
            Insets in = getInsets();
            return new Dimension(w + in.left + in.right, h + in.top + in.bottom);
        }

        @Override
        public Dimension minimumLayoutSize(Container parent) {
            int h = 0;
            for (Section s : sections()) {
                h += header(s);
            }
            Insets in = getInsets();
            return new Dimension(0, h + in.top + in.bottom);
        }

        private int header(Section s) {
            return s.header.isVisible() ? s.header.getPreferredSize().height : 0;
        }

        @Override
        public void layoutContainer(Container parent) {
            Insets in = getInsets();
            int width = getWidth() - in.left - in.right;
            java.util.List<Section> all = sections();
            int free = getHeight() - in.top - in.bottom;
            java.util.Map<Section, Integer> heights = new java.util.HashMap<>();
            java.util.List<Section> shared = new java.util.ArrayList<>();
            Section last = null;
            for (Section s : all) {
                free -= header(s);
                if (open(s)) {
                    last = s;
                    if (s.size > 0) {
                        heights.put(s, s.size);
                    } else if (!s.fill) {
                        heights.put(s, s.content.getPreferredSize().height);
                    } else {
                        shared.add(s);
                    }
                }
            }
            int used = heights.values().stream().mapToInt(Integer::intValue).sum();
            int rest = free - used;
            for (int i = 0; i < shared.size(); i++) {
                int part = rest / shared.size() + (i == shared.size() - 1 ? rest % shared.size() : 0);
                heights.put(shared.get(i), Math.max(0, part));
            }
            if (shared.isEmpty() && last != null) {
                heights.put(last, Math.max(0, heights.get(last) + rest));
            }
            // too little room: take it from the open sections, the last ones first
            int over = heights.values().stream().mapToInt(Integer::intValue).sum() - Math.max(0, free);
            for (int i = all.size() - 1; i >= 0 && over > 0; i--) {
                Section s = all.get(i);
                if (heights.containsKey(s)) {
                    int take = Math.min(over, Math.max(0, heights.get(s) - MIN));
                    heights.put(s, heights.get(s) - take);
                    over -= take;
                }
            }
            for (int i = all.size() - 1; i >= 0 && over > 0; i--) {
                Section s = all.get(i);
                if (heights.containsKey(s)) {
                    int take = Math.min(over, heights.get(s));
                    heights.put(s, heights.get(s) - take);
                    over -= take;
                }
            }
            int y = in.top;
            for (Section s : all) {
                int h = header(s) + heights.getOrDefault(s, 0);
                s.setBounds(in.left, y, width, h);
                s.validate();
                y += h;
            }
        }
    }

    /** Opens a section from the keyboard: not as a thin strip, at least a third of the height is its own. */
    void reveal(Section section) {
        if (!section.expanded) {
            setExpanded(section, true);
        }
        javax.swing.SwingUtilities.invokeLater(() -> giveRoom(section)); // when the stack has its size
    }

    void giveRoom(Section section) {
        validate();
        if (getHeight() > 0 && contentHeight(section) < getHeight() / 3) {
            for (Section s : sections()) {
                s.size = -1; // equal shares again; sizes dragged before stay saved for the next start
            }
            revalidate();
            repaint();
        }
    }

    void setExpanded(Section section, boolean expanded) {
        section.expanded = expanded;
        if (remember) {
            Settings.setExpanded(section.key, expanded);
        }
        relayout();
    }

    /**
     * One section alone is always open. It has a header only when it can be dragged into another view: without one there
     * would be nothing to take it by.
     */
    private void relayout() {
        int count = getComponentCount();
        for (int i = 0; i < count; i++) {
            Section s = (Section) getComponent(i);
            s.header.setVisible(count > 1 || view != null && SectionLayout.isMovable(s.key));
            s.header.chevron(s.expanded || count == 1);
            if (count == 1) {
                s.header.setIcon(null);
            }
            s.header.setDivider(i > 0); // a line between sections
            s.content.setVisible(s.expanded || count == 1);
            if (s.content.isVisible() && s.content instanceof LazyContent) {
                ((LazyContent) s.content).realize(); // first shown: build it now
            }
        }
        revalidate();
        repaint();
    }
}
