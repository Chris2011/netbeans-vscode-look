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
        } finally {
            s.close();
            javax.swing.SwingUtilities.invokeAndWait(frame::dispose);
        }
    }
}
