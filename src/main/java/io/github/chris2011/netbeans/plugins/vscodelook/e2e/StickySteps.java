package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.common.StickyScroll;
import io.github.chris2011.netbeans.plugins.vscodelook.focus.EditorSticky;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.awt.Component;
import java.awt.Container;
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.util.List;
import javax.swing.JFrame;
import javax.swing.JScrollPane;
import javax.swing.JTree;
import javax.swing.JViewport;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import org.openide.windows.WindowManager;

/** Sticky scroll (SPEC.md 2z): every shown tree gets it; parents at the top, a click shows one, option off. */
final class StickySteps extends E2ESupport {

    private static JTree inside(Container c) {
        for (Component child : c.getComponents()) {
            if (child instanceof JTree && child.isShowing()) {
                return (JTree) child;
            }
            JTree t = child instanceof Container ? inside((Container) child) : null;
            if (t != null) {
                return t;
            }
        }
        return null;
    }

    /** In a real editor: class and method at the top in its colors, a click goes there, the menu item switches it off. */
    public Boolean editor() throws Exception {
        ViewModeSteps.open(ViewModeSteps.longJava());
        waitFor(() -> { // on the EDT
            javax.swing.text.JTextComponent e = org.netbeans.api.editor.EditorRegistry.lastFocusedComponent();
            return e != null && e.getDocument().getLength() > 10_000;
        });
        javax.swing.text.JTextComponent editor = onEdt(() -> org.netbeans.api.editor.EditorRegistry.lastFocusedComponent());
        String line = "counter += value * 200;";
        String shown = waitForValue(() -> onEdt(() -> {
            int at = editor.getDocument().getText(0, editor.getDocument().getLength()).indexOf(line);
            java.awt.Rectangle r = editor.modelToView2D(at).getBounds();
            JViewport port = (JViewport) javax.swing.SwingUtilities.getAncestorOfClass(JViewport.class, editor);
            port.setViewPosition(new Point(0, r.y - 2 * r.height + 1)); // right below the two lines
            return EditorSticky.shown(editor).toString();
        }), s -> s.contains("method200("));
        Thread.sleep(800);
        snapshot(ViewModeSteps.main(), "sticky-editor.png");
        onEdt(() -> { // each part painted alone, the shadow too: was an IndexOutOfBoundsException
            Component sticky = ToastSteps.named(editor, "editorSticky");
            java.awt.Graphics2D g = new java.awt.image.BufferedImage(sticky.getWidth(), sticky.getHeight(),
                    java.awt.image.BufferedImage.TYPE_INT_RGB).createGraphics();
            for (int y = 0; y < sticky.getHeight(); y++) {
                g.setClip(0, y, sticky.getWidth(), 1);
                sticky.paint(g);
            }
            g.dispose();
            return null;
        });
        String clicked = onEdt(() -> {
            Component sticky = ToastSteps.named(editor, "editorSticky");
            int row = (sticky.getHeight() - 4) / 2;
            sticky.dispatchEvent(new MouseEvent(sticky, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(),
                    MouseEvent.BUTTON1_DOWN_MASK, 80, row + 3, 1, false, MouseEvent.BUTTON1));
            return editor.getDocument().getText(editor.getCaretPosition(), 24);
        });
        javax.swing.Action toggle = org.openide.filesystems.FileUtil.getConfigObject(
                "Actions/View/io-github-chris2011-netbeans-plugins-vscodelook-view-stickyScroll.instance", javax.swing.Action.class);
        onEdt(() -> {
            toggle.actionPerformed(new java.awt.event.ActionEvent(editor, 0, ""));
            return null;
        });
        String off = waitForValue(() -> onEdt(() -> EditorSticky.shown(editor).toString()), "[]"::equals);
        onEdt(() -> {
            Settings.prefs().remove(EditorSticky.KEY);
            return null;
        });
        ViewModeSteps.open(ViewModeSteps.java());
        if (!shown.matches("\\[.*class .*, public String method200\\(.*") || !clicked.startsWith("public String method200(") || !"[]".equals(off)) {
            throw new AssertionError("shown " + shown + ", clicked [" + clicked + "], off " + off);
        }
        return true;
    }

    public Boolean sticky() throws Exception {
        // the explorer's tree has it; a click would hide an Explorer that is open
        onEdt(() -> {
            io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar.show("explorer", false);
            return null;
        });
        boolean explorer = waitFor(() -> {
            JTree t = inside(((JFrame) WindowManager.getDefault().getMainWindow()).getContentPane());
            return t != null && StickyScroll.installed(t) && !t.getScrollsOnExpand();
        });
        // a tree of any window, shown now
        JFrame frame = onEdt(() -> {
            DefaultMutableTreeNode root = new DefaultMutableTreeNode("root");
            for (String top : new String[] {"src", "test"}) {
                DefaultMutableTreeNode t = new DefaultMutableTreeNode(top);
                DefaultMutableTreeNode pkg = new DefaultMutableTreeNode(top + "-demo");
                for (int i = 1; i <= 30; i++) {
                    pkg.add(new DefaultMutableTreeNode(top + "-File" + i + ".java"));
                }
                t.add(pkg);
                root.add(t);
            }
            JTree tree = new JTree(new DefaultTreeModel(root));
            tree.setName("sticky.tree");
            tree.setRootVisible(false);
            tree.setShowsRootHandles(true);
            for (int r = 0; r < tree.getRowCount(); r++) {
                tree.expandRow(r);
            }
            JFrame f = new JFrame("Sticky Scroll");
            f.getContentPane().add(new JScrollPane(tree));
            f.setSize(320, 300);
            f.setLocationRelativeTo(null);
            f.setVisible(true);
            return f;
        });
        try {
            JTree tree = onEdt(() -> inside(frame.getContentPane()));
            boolean attached = waitFor(() -> StickyScroll.installed(tree));
            onEdt(() -> {
                int row = 12; // src-File10.java at the top
                java.awt.Rectangle r = tree.getRowBounds(row);
                ((JViewport) tree.getParent()).setViewPosition(new Point(0, r.y));
                return null;
            });
            String shown = waitForValue(() -> onEdt(() -> StickyScroll.shown(tree).toString()), "[src, src-demo]"::equals);
            Thread.sleep(300);
            snapshot(frame, "sticky-scroll.png");
            // a click on "src-demo" shows it in the tree, selected
            String clicked = onEdt(() -> {
                Component sticky = ToastSteps.named(tree, "stickyScroll");
                int y = tree.getRowBounds(0).height + 2;
                sticky.dispatchEvent(new MouseEvent(sticky, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(),
                        MouseEvent.BUTTON1_DOWN_MASK, 40, y, 1, false, MouseEvent.BUTTON1));
                return String.valueOf(tree.getSelectionPath() == null ? null : tree.getSelectionPath().getLastPathComponent());
            });
            // where it stood: here at the top of the tree, nothing above it to stay
            String afterClick = waitForValue(() -> onEdt(() -> StickyScroll.shown(tree).toString()), "[]"::equals);
            // near the end of src: test pushes it out
            onEdt(() -> {
                int last = 31; // src-File30.java, test below it
                java.awt.Rectangle r = tree.getRowBounds(last);
                ((JViewport) tree.getParent()).setViewPosition(new Point(0, r.y + r.height / 2));
                return null;
            });
            String pushed = waitForValue(() -> onEdt(() -> StickyScroll.shown(tree).toString()), "[src]"::equals);
            // option off
            onEdt(() -> {
                Settings.prefs().putBoolean(StickyScroll.KEY, false);
                return null;
            });
            String off = waitForValue(() -> onEdt(() -> StickyScroll.shown(tree).toString()), "[]"::equals);
            onEdt(() -> {
                Settings.prefs().remove(StickyScroll.KEY);
                return null;
            });
            // the hand over a row, the arrow again when the mouse leaves (HandCursor)
            String hand = onEdt(() -> {
                java.awt.Rectangle r = tree.getRowBounds(tree.getRowCount() - 1);
                tree.dispatchEvent(new MouseEvent(tree, MouseEvent.MOUSE_MOVED, System.currentTimeMillis(), 0,
                        r.x + 2, r.y + 2, 0, false));
                boolean over = io.github.chris2011.netbeans.plugins.vscodelook.common.HandCursor.shows(tree);
                tree.dispatchEvent(new MouseEvent(tree, MouseEvent.MOUSE_EXITED, System.currentTimeMillis(), 0, -1, -1, 0, false));
                return over + " " + tree.getCursor().getType();
            });
            List<Object> report = List.of(explorer, attached, shown, clicked, afterClick, pushed, off, hand);
            if (!explorer || !attached || !"[src, src-demo]".equals(shown) || !"src-demo".equals(clicked)
                    || !"[]".equals(afterClick) || !"[src]".equals(pushed) || !"[]".equals(off) || !"true 0".equals(hand)) {
                throw new AssertionError("explorer, attached, shown, clicked, after the click, pushed, off, hand: " + report);
            }
            return true;
        } finally {
            onEdt(() -> {
                frame.dispose();
                return null;
            });
        }
    }
}
