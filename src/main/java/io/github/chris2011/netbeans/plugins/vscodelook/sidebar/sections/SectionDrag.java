package io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections;

import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityHost;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityTab;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.WorkspaceColors;

import java.awt.Component;
import java.awt.Graphics;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DragGestureEvent;
import java.awt.dnd.DragSource;
import java.awt.dnd.DragSourceAdapter;
import java.awt.dnd.DragSourceDropEvent;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetAdapter;
import java.awt.dnd.DropTargetDragEvent;
import java.awt.dnd.DropTargetDropEvent;
import java.awt.dnd.DropTargetEvent;
import javax.swing.JComponent;
import javax.swing.JRootPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * Dragging a section header (SPEC.md 2.3b): drop it higher or lower in its view, into another open view, or hover
 * over an activity bar icon to open that view and drop it there (dropping on the icon, framed, appends it). Between two
 * icons (on the edge of one, a line) or below them it becomes a view of its own at that place.
 * While dragging, a transparent drop layer lies over the main window as its glass pane, so trees with their own
 * drag and drop do not swallow the drop; the previous glass pane comes back when the drag ends.
 */
public final class SectionDrag {

    /** JVM-local, so the drag is no text for trees, editors or other programs. */
    static final DataFlavor FLAVOR = flavor();
    static final int HOVER_OPENS_MS = 600;

    private SectionDrag() {
    }

    private static DataFlavor flavor() {
        try {
            return new DataFlavor(DataFlavor.javaJVMLocalObjectMimeType + ";class=" + Payload.class.getName(),
                    "VS Code Look section", Payload.class.getClassLoader());
        } catch (ClassNotFoundException ex) {
            throw new IllegalStateException(ex);
        }
    }

    static void draggable(Section section) {
        DragSource.getDefaultDragSource().createDefaultDragGestureRecognizer(section.header, DnDConstants.ACTION_MOVE,
                e -> {
                    Sections stack = (Sections) section.getParent();
                    if (stack == null || !stack.isResizing()) { // a drag on the sash resizes instead
                        start(e, section.key, stack);
                    }
                });
    }

    private static void start(DragGestureEvent e, String key, Sections source) {
        JRootPane root = SwingUtilities.getRootPane(e.getComponent());
        if (root == null) {
            return;
        }
        Component previous = root.getGlassPane();
        boolean wasVisible = previous.isVisible();
        Layer layer = new Layer(root, key, source != null && source.localOrder != null ? source : null,
                source != null && source.getComponentCount() == 1);
        root.setGlassPane(layer);
        layer.setVisible(true);
        try {
            e.startDrag(DragSource.DefaultMoveDrop, new Payload(key), new DragSourceAdapter() {
                @Override
                public void dragDropEnd(DragSourceDropEvent dsde) {
                    layer.stop();
                    root.setGlassPane(previous);
                    previous.setVisible(wasVisible);
                }
            });
        } catch (RuntimeException ex) { // e.g. a drag already in progress
            layer.stop();
            root.setGlassPane(previous);
            previous.setVisible(wasVisible);
        }
    }

    /** Where a point of the root pane drops: a view stack with an index, or an activity bar view. */
    public static final class Target {
        public final Sections stack;
        public final int index;
        public final String barView;
        /** Between or below the icons: the section becomes a view of its own, before the icon at {@code index}. */
        public final boolean newView;
        final ActivityBar bar;
        /** The icon of {@code barView}. */
        Component icon;

        Target(Sections stack, int index, String barView) {
            this(stack, index, barView, null);
        }

        Target(Sections stack, int index, String barView, ActivityBar newViewOn) {
            this.stack = stack;
            this.index = index;
            this.barView = barView;
            this.newView = newViewOn != null;
            this.bar = newViewOn;
        }
    }

    /** The drop target under {@code p} (root pane coordinates), ignoring the glass pane; null when none. */
    public static Target targetAt(JRootPane root, Point p) {
        return targetAt(root, p, null);
    }

    /** With {@code local}: a section of a locally ordered stack, which only moves inside that stack. */
    public static Target targetAt(JRootPane root, Point p, Sections local) {
        Point lp = SwingUtilities.convertPoint(root, p, root.getLayeredPane());
        Component c = SwingUtilities.getDeepestComponentAt(root.getLayeredPane(), lp.x, lp.y);
        for (Component x = c; x != null; x = x.getParent()) {
            if (local != null) {
                if (x == local) {
                    return new Target(local, local.movableIndexAt(SwingUtilities.convertPoint(root, p, local).y), null);
                }
                continue;
            }
            if (x instanceof ActivityTab) {
                String view = ((ActivityTab) x).item.viewId;
                boolean into = view != null && SideBar.VIEWS.containsKey(view);
                ActivityBar bar = (ActivityBar) SwingUtilities.getAncestorOfClass(ActivityBar.class, x);
                int slot = java.util.Arrays.asList(bar.top.getComponents()).indexOf(x);
                if (slot < 0) { // the options at the bottom
                    return new Target(null, bar.top.getComponentCount(), null, bar);
                }
                int y = SwingUtilities.convertPoint(root, p, x).y;
                int edge = x.getHeight() / 6; // the icons touch each other: the gap between two is what no picture covers
                if (y < edge || y >= x.getHeight() - edge) {
                    return new Target(null, y < edge ? slot : slot + 1, null, bar);
                }
                if (!into) { // a window of NetBeans takes no sections
                    return null;
                }
                Target t = new Target(null, Integer.MAX_VALUE, view);
                t.icon = x;
                return t;
            }
            if (x instanceof ActivityBar) { // below the icons
                return new Target(null, ((ActivityBar) x).top.getComponentCount(), null, (ActivityBar) x);
            }
            if (x instanceof Sections && ((Sections) x).view != null) {
                Sections s = (Sections) x;
                return new Target(s, s.movableIndexAt(SwingUtilities.convertPoint(root, p, s).y), null);
            }
        }
        return null;
    }

    /** Moves the section to the target; {@code alone}: it is all there is in its view, which then moves on the bar. */
    public static void drop(String key, Target t, JRootPane root, boolean alone) {
        if (t.stack != null && t.stack.localOrder != null) {
            t.stack.moveLocal(key, t.index);
        } else if (t.newView) {
            String view = alone ? SectionLayout.viewOf(key) : CustomViews.create(key, groupIcon(key));
            t.bar.place(view, t.index);
            showIn(root, view);
        } else if (t.barView != null) {
            SectionLayout.move(key, t.barView, Integer.MAX_VALUE);
            showIn(root, t.barView);
        } else {
            SectionLayout.move(key, t.stack.view, t.index);
        }
    }

    /** Shows a view in the window of {@code root}: the main side bar, or that of a project window. */
    private static void showIn(JRootPane root, String view) {
        ActivityHost host = ProjectScope.of(root).host();
        if (host != null) {
            host.show(view);
        } else {
            SideBar.show(view, false);
        }
    }

    private static boolean isShowingIn(JRootPane root, String view) {
        ActivityHost host = ProjectScope.of(root).host();
        return host != null ? host.isShowing(view) : SideBar.isShowing(view);
    }

    /** The icon of the view the section is in now (its group), for a view made of it. */
    static String groupIcon(String key) {
        String view = SectionLayout.viewOf(key);
        for (io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityItem item : ActivityBar.items()) {
            if (view != null && view.equals(item.viewId)) {
                return item.icon;
            }
        }
        return "files";
    }

    public static final class Payload implements Transferable {
        final String key;

        Payload(String key) {
            this.key = key;
        }

        @Override
        public DataFlavor[] getTransferDataFlavors() {
            return new DataFlavor[] {FLAVOR};
        }

        @Override
        public boolean isDataFlavorSupported(DataFlavor flavor) {
            return FLAVOR.equals(flavor);
        }

        @Override
        public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
            if (!isDataFlavorSupported(flavor)) {
                throw new UnsupportedFlavorException(flavor);
            }
            return this;
        }
    }

    /** The glass pane during a drag: finds the target, shows the insertion line, opens a view on icon hover. */
    static final class Layer extends JComponent {
        private final JRootPane root;
        private final String key;
        /** The locally ordered stack the section comes from, or null. */
        private final Sections local;
        /** The insertion line, or the icon the section goes into. */
        private Rectangle line;
        private boolean frame;
        /** The mark is on the activity bar. */
        private boolean onBar;
        private String hoverView;
        private final Timer hover;

        Layer(JRootPane root, String key, Sections local, boolean alone) {
            this.root = root;
            this.key = key;
            this.local = local;
            setOpaque(false);
            hover = new Timer(HOVER_OPENS_MS, e -> {
                if (hoverView != null) {
                    showIn(root, hoverView);
                }
            });
            hover.setRepeats(false);
            setDropTarget(new DropTarget(this, DnDConstants.ACTION_MOVE, new DropTargetAdapter() {
                @Override
                public void dragOver(DropTargetDragEvent e) {
                    if (!e.isDataFlavorSupported(FLAVOR)) {
                        e.rejectDrag();
                        return;
                    }
                    if (over(e.getLocation()) == null) {
                        e.rejectDrag();
                    } else {
                        e.acceptDrag(DnDConstants.ACTION_MOVE);
                    }
                }

                @Override
                public void dragExit(DropTargetEvent e) {
                    show(null);
                }

                @Override
                public void drop(DropTargetDropEvent e) {
                    Target t = targetAt(root, e.getLocation(), local);
                    show(null);
                    if (t == null || !e.isDataFlavorSupported(FLAVOR)) {
                        e.rejectDrop();
                        return;
                    }
                    e.acceptDrop(DnDConstants.ACTION_MOVE);
                    SectionDrag.drop(Layer.this.key, t, root, alone);
                    e.dropComplete(true);
                }
            }, true));
        }

        /** The mouse is here: marks where the section goes. */
        Target over(Point p) {
            Target t = targetAt(root, p, local);
            show(t);
            return t;
        }

        private void show(Target t) {
            String view = t == null ? null : t.barView;
            if (view == null || !view.equals(hoverView)) {
                hover.stop();
                hoverView = view;
                if (view != null && !isShowingIn(root, view)) {
                    hover.restart();
                }
            }
            Rectangle next = null;
            frame = t != null && t.icon != null;
            onBar = frame || t != null && t.newView;
            if (frame) {
                next = SwingUtilities.convertRectangle(t.icon.getParent(), t.icon.getBounds(), this);
            } else if (t != null && t.newView) { // where its icon will be
                java.awt.Container top = t.bar.top;
                int n = top.getComponentCount();
                Point o = SwingUtilities.convertPoint(top, 0, t.index < n ? top.getComponent(t.index).getY()
                        : n == 0 ? 0 : top.getComponent(n - 1).getY() + top.getComponent(n - 1).getHeight(), this);
                next = new Rectangle(o.x + 6, Math.max(0, o.y - 1), top.getWidth() - 12, 3);
            } else if (t != null && t.stack != null) {
                Point o = SwingUtilities.convertPoint(t.stack, 0, t.stack.lineY(t.index), this);
                next = new Rectangle(o.x, Math.max(0, o.y - 1), t.stack.getWidth(), 2);
            }
            if (!java.util.Objects.equals(next, line)) {
                line = next;
                repaint();
            }
        }

        void stop() {
            hover.stop();
            setVisible(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            if (line != null) {
                g.setColor(onBar && WorkspaceColors.of(this) != null // blue may be the bar's own color
                        ? Colors.color("ActivityBar.foreground", "#D7D7D7", "#202020")
                        : Colors.color("VSCodeLook.dropLine", "#0078D4", "#0069CC"));
                if (frame) {
                    g.drawRect(line.x + 3, line.y + 3, line.width - 7, line.height - 7);
                    g.drawRect(line.x + 4, line.y + 4, line.width - 9, line.height - 9);
                } else {
                    g.fillRect(line.x, line.y, line.width, line.height);
                }
            }
        }
    }
}
