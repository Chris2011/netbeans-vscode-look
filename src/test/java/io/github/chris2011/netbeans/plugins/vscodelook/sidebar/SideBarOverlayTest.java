package io.github.chris2011.netbeans.plugins.vscodelook.sidebar;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.awt.BorderLayout;
import java.awt.EventQueue;
import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.junit.Assume;
import org.junit.Test;

/** Hover view (SPEC.md 2.2): lies over the editor next to the bar, closes on a click elsewhere or Esc. */
public class SideBarOverlayTest {

    @Test
    public void overlayLiesOverTheEditorAndClosesOnClickElsewhereAndEsc() throws Exception {
        Assume.assumeFalse("needs a display", GraphicsEnvironment.isHeadless());
        JFrame frame = new JFrame();
        JPanel bar = new JPanel();
        JPanel editor = new JPanel();
        JLabel view = new JLabel("view");
        SwingUtilities.invokeAndWait(() -> {
            bar.setPreferredSize(new java.awt.Dimension(48, 400));
            frame.getContentPane().add(bar, BorderLayout.WEST);
            frame.getContentPane().add(editor, BorderLayout.CENTER);
            frame.setSize(800, 500);
            frame.setVisible(true);
        });
        try {
            int editorWidth = edtInt(editor::getWidth);
            SwingUtilities.invokeAndWait(() -> SideBarOverlay.show(frame.getRootPane(), bar, view, "Search", 300));
            assertTrue(SwingUtilities.isDescendingFrom(view, frame.getRootPane().getLayeredPane()));
            assertEquals("the editor keeps its size (not pushed aside)", editorWidth, edtInt(editor::getWidth));
            int layer = edtInt(() -> JLayeredPane.getLayer((javax.swing.JComponent) view.getParent()));
            assertEquals(JLayeredPane.PALETTE_LAYER.intValue(), layer);
            assertEquals(48, edtInt(() -> SwingUtilities.convertPoint(view, 0, 0, frame.getContentPane()).x
                    - ((java.awt.Container) view.getParent()).getInsets().left));

            // a click into the view keeps it open
            post(new MouseEvent(view, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(), 0, 5, 5, 1, false));
            assertTrue(edtBool(SideBarOverlay::isShowing));
            // a click on the editor closes it
            post(new MouseEvent(editor, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(), 0, 50, 50, 1, false));
            assertFalse(edtBool(SideBarOverlay::isShowing));
            assertSame("the view component is free again", null, view.getParent() == null ? null : view.getParent().getParent());

            // Esc closes it, too
            SwingUtilities.invokeAndWait(() -> SideBarOverlay.show(frame.getRootPane(), bar, view, "Search", 300));
            post(new KeyEvent(editor, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, KeyEvent.VK_ESCAPE, KeyEvent.CHAR_UNDEFINED));
            assertFalse(edtBool(SideBarOverlay::isShowing));
        } finally {
            SwingUtilities.invokeAndWait(() -> {
                SideBarOverlay.close();
                frame.dispose();
            });
        }
    }

    /** Through the event queue, so AWT event listeners see it; then wait until it and its follow-ups ran. */
    private static void post(java.awt.AWTEvent e) throws Exception {
        Toolkit.getDefaultToolkit().getSystemEventQueue().postEvent(e);
        for (int i = 0; i < 3; i++) {
            EventQueue.invokeAndWait(() -> { });
        }
    }

    private static int edtInt(java.util.function.IntSupplier s) throws Exception {
        int[] out = new int[1];
        SwingUtilities.invokeAndWait(() -> out[0] = s.getAsInt());
        return out[0];
    }

    private static boolean edtBool(java.util.function.BooleanSupplier s) throws Exception {
        boolean[] out = new boolean[1];
        SwingUtilities.invokeAndWait(() -> out[0] = s.getAsBoolean());
        return out[0];
    }
}
