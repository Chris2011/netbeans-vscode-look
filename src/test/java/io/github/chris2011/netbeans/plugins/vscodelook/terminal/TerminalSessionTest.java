package io.github.chris2011.netbeans.plugins.vscodelook.terminal;

import static org.junit.Assert.assertTrue;

import java.awt.GraphicsEnvironment;
import java.io.File;
import java.util.List;
import java.util.Map;
import org.junit.Assume;
import org.junit.Test;

/** A real shell in a real pseudo terminal (pty4j) shown by JediTerm: what is typed runs, its output is on screen. */
public class TerminalSessionTest {

    @Test
    public void shellRunsInThePtyAndPrintsToTheScreen() throws Exception {
        Assume.assumeFalse("needs a display", GraphicsEnvironment.isHeadless());
        boolean windows = TerminalProfiles.isWindows();
        TerminalProfiles.Profile shell = windows
                ? new TerminalProfiles.Profile("cmd", List.of(System.getenv().getOrDefault("ComSpec", "cmd.exe")), Map.of())
                : new TerminalProfiles.Profile("sh", List.of("/bin/sh"), Map.of());
        File dir = new File(System.getProperty("java.io.tmpdir"));
        String[] clipboard = {""};
        TerminalSession.clipboard = () -> new com.jediterm.terminal.TerminalCopyPasteHandler() {
            @Override
            public void setContents(String text, boolean selection) {
                clipboard[0] = text;
            }

            @Override
            public String getContents(boolean selection) {
                return clipboard[0];
            }
        };
        // started on a worker thread that ends afterwards, as the terminal panel does
        TerminalSession s = org.openide.util.RequestProcessor.getDefault().submit(() -> TerminalSession.startShell(shell, dir)).get();
        s.past.accept(List.of("of the last session", "x".repeat(300)));
        javax.swing.JFrame frame = new javax.swing.JFrame();
        try {
            // shown and resized as in the IDE panel: JediTerm resizes the pty and may answer terminal queries
            javax.swing.SwingUtilities.invokeAndWait(() -> {
                frame.add(s.component);
                frame.setSize(900, 300);
                frame.setVisible(true);
                s.component.requestFocusInWindow();
            });
            // the terminal panel re-parents the widget when terminals are added, split or killed
            for (int i = 0; i < 3; i++) {
                javax.swing.SwingUtilities.invokeAndWait(() -> {
                    frame.getContentPane().removeAll();
                    frame.validate();
                    frame.add(new javax.swing.JSplitPane(javax.swing.JSplitPane.HORIZONTAL_SPLIT, s.component, new javax.swing.JLabel("x")));
                    frame.validate();
                });
                Thread.sleep(200);
            }
            javax.swing.SwingUtilities.invokeAndWait(() -> { // room on the screen: not filled with the lines above
                frame.setSize(1300, 700);
                frame.validate();
            });
            Thread.sleep(500);
            // real keyboard focus, as in the IDE (a background test window does not get it by itself)
            javax.swing.SwingUtilities.invokeAndWait(() -> {
                java.awt.Component panel = ((com.jediterm.terminal.ui.JediTermWidget) s.component).getTerminalPanel();
                panel.dispatchEvent(new java.awt.event.FocusEvent(panel, java.awt.event.FocusEvent.FOCUS_GAINED));
            });
            long ready = System.currentTimeMillis() + 20_000;
            while (System.currentTimeMillis() < ready && !s.screenText().contains(dir.getName())) {
                Thread.sleep(100);
            }
            Thread.sleep(500);
            s.send("echo vscodelook-" + "marker" + (windows ? "\r" : "\n"));
            long end = System.currentTimeMillis() + 20_000;
            // the typed command echoes the marker too: wait for the output line itself
            while (System.currentTimeMillis() < end && !s.screenText().lines().anyMatch(l -> l.trim().equals("vscodelook-marker"))) {
                Thread.sleep(100);
            }
            String screen = s.screenText();
            // the typed line echoes the command; the output line shows the marker without "echo "
            assertTrue("screen:\n" + screen, screen.lines().anyMatch(l -> l.trim().equals("vscodelook-marker")));
            assertTrue("screen:\n" + screen, !screen.contains("last session") && !screen.contains("xxx"));
            int above = ((com.jediterm.terminal.ui.JediTermWidget) s.component).getTerminalPanel().getVerticalScrollModel().getMinimum();
            assertTrue("lines to scroll to: " + above, above <= -4);
            List<String> kept = s.text.get();
            assertTrue("kept: " + kept, kept.indexOf("of the last session") == 0 && kept.get(1).equals("x".repeat(300))
                    && kept.get(2).equals(TerminalSession.RESTORED) && kept.lastIndexOf("vscodelook-marker") > 2);

            // Ctrl+V and the right button paste, the right button copies what is selected
            com.jediterm.terminal.ui.TerminalPanel cells = ((com.jediterm.terminal.ui.JediTermWidget) s.component).getTerminalPanel();
            if (windows) {
                clipboard[0] = "echo by-key ";
                boolean consumed = edt(() -> {
                    java.awt.event.KeyEvent v = new java.awt.event.KeyEvent(cells, java.awt.event.KeyEvent.KEY_PRESSED, 0,
                            java.awt.event.InputEvent.CTRL_DOWN_MASK, java.awt.event.KeyEvent.VK_V, '\u0016');
                    cells.processKeyEvent(v);
                    cells.processKeyEvent(new java.awt.event.KeyEvent(cells, java.awt.event.KeyEvent.KEY_TYPED, 0,
                            java.awt.event.InputEvent.CTRL_DOWN_MASK, java.awt.event.KeyEvent.VK_UNDEFINED, '\u0016'));
                    return v.isConsumed();
                });
                assertTrue("Ctrl+V goes no further", consumed);
            }
            clipboard[0] = "by-mouse";
            edt(() -> {
                mouse(cells, java.awt.event.MouseEvent.MOUSE_PRESSED, 50, 5, java.awt.event.MouseEvent.BUTTON3);
                mouse(cells, java.awt.event.MouseEvent.MOUSE_RELEASED, 50, 5, java.awt.event.MouseEvent.BUTTON3);
                mouse(cells, java.awt.event.MouseEvent.MOUSE_CLICKED, 50, 5, java.awt.event.MouseEvent.BUTTON3);
                return null;
            });
            String typed = windows ? "echo by-key by-mouse" : "by-mouse";
            end = System.currentTimeMillis() + 10_000;
            while (System.currentTimeMillis() < end && !s.screenText().contains(typed)) {
                Thread.sleep(50);
            }
            assertTrue("screen:\n" + s.screenText(), s.screenText().contains(typed) && !s.screenText().contains("^V"));
            boolean selected = edt(() -> {
                mouse(cells, java.awt.event.MouseEvent.MOUSE_PRESSED, 2, 5, java.awt.event.MouseEvent.BUTTON1);
                mouse(cells, java.awt.event.MouseEvent.MOUSE_DRAGGED, 120, 5, java.awt.event.MouseEvent.BUTTON1);
                mouse(cells, java.awt.event.MouseEvent.MOUSE_RELEASED, 120, 5, java.awt.event.MouseEvent.BUTTON1);
                boolean some = cells.getSelection() != null;
                mouse(cells, java.awt.event.MouseEvent.MOUSE_RELEASED, 50, 5, java.awt.event.MouseEvent.BUTTON3);
                return some && cells.getSelection() == null;
            });
            assertTrue("selected, then not any more", selected);
            assertTrue("copied: " + clipboard[0], !clipboard[0].equals("by-mouse") && screenLine(s, clipboard[0]));

            // with a selection Ctrl+C and Enter copy it, also when held down: the text typed so far stays as it is
            String before = s.screenText();
            for (int key : new int[] {java.awt.event.KeyEvent.VK_C, java.awt.event.KeyEvent.VK_ENTER}) {
                clipboard[0] = "";
                boolean gone = edt(() -> {
                    mouse(cells, java.awt.event.MouseEvent.MOUSE_PRESSED, 2, 5, java.awt.event.MouseEvent.BUTTON1);
                    mouse(cells, java.awt.event.MouseEvent.MOUSE_DRAGGED, 120, 5, java.awt.event.MouseEvent.BUTTON1);
                    mouse(cells, java.awt.event.MouseEvent.MOUSE_RELEASED, 120, 5, java.awt.event.MouseEvent.BUTTON1);
                    boolean some = cells.getSelection() != null;
                    key(cells, key, java.awt.event.KeyEvent.KEY_PRESSED, java.awt.event.KeyEvent.KEY_TYPED,
                            java.awt.event.KeyEvent.KEY_PRESSED, java.awt.event.KeyEvent.KEY_TYPED, java.awt.event.KeyEvent.KEY_RELEASED);
                    return some && cells.getSelection() == null;
                });
                Thread.sleep(700);
                assertTrue("selected, then not any more", gone);
                assertTrue("copied: " + clipboard[0], screenLine(s, clipboard[0]));
                assertTrue("screen:\n" + s.screenText(), s.screenText().equals(before));
            }
            edt(() -> { // without one Ctrl+C is the shell's again
                key(cells, java.awt.event.KeyEvent.VK_C, java.awt.event.KeyEvent.KEY_PRESSED, java.awt.event.KeyEvent.KEY_TYPED,
                        java.awt.event.KeyEvent.KEY_RELEASED);
                return null;
            });
            end = System.currentTimeMillis() + 10_000;
            while (System.currentTimeMillis() < end && s.screenText().equals(before)) {
                Thread.sleep(50);
            }
            assertTrue("screen:\n" + s.screenText(), !s.screenText().equals(before));
        } finally {
            TerminalSession.clipboard = com.jediterm.terminal.DefaultTerminalCopyPasteHandler::new;
            s.close();
            javax.swing.SwingUtilities.invokeAndWait(frame::dispose);
        }
    }

    private static boolean screenLine(TerminalSession s, String text) {
        return !text.isBlank() && s.screenText().contains(text.strip());
    }

    private static void mouse(java.awt.Component c, int id, int x, int y, int button) {
        c.dispatchEvent(new java.awt.event.MouseEvent(c, id, System.currentTimeMillis(),
                java.awt.event.InputEvent.getMaskForButton(button), x, y, 1, false, button));
    }

    /** Ctrl+C or Enter, as the events of a real key. */
    private static void key(com.jediterm.terminal.ui.TerminalPanel c, int key, int... ids) {
        boolean enter = key == java.awt.event.KeyEvent.VK_ENTER;
        for (int id : ids) {
            c.processKeyEvent(new java.awt.event.KeyEvent(c, id, 0, enter ? 0 : java.awt.event.InputEvent.CTRL_DOWN_MASK,
                    id == java.awt.event.KeyEvent.KEY_TYPED ? java.awt.event.KeyEvent.VK_UNDEFINED : key, enter ? '\n' : '\u0003'));
        }
    }

    private static <T> T edt(java.util.concurrent.Callable<T> c) throws Exception {
        java.util.concurrent.FutureTask<T> t = new java.util.concurrent.FutureTask<>(c);
        javax.swing.SwingUtilities.invokeAndWait(t);
        return t.get();
    }
}
