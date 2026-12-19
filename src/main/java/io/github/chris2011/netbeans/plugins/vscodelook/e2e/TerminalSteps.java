package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalPanel;
import io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalProfiles;
import io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalSession;
import java.io.File;
import org.openide.filesystems.FileUtil;

/** E2E: integrated terminal: real shell, split/rename/hide, open in terminal. */
public final class TerminalSteps extends E2ESupport {

    public Boolean terminalShell() throws Exception {
        File b = projectB();
        if (b == null) {
            return null;
        }
        TerminalPanel panel = onEdt(TerminalPanel::get);
        onEdt(() -> {
            panel.newTerminal(TerminalProfiles.preferred(), b);
            return null;
        });
        if (!waitFor(() -> panel.sessions().size() == 1)) {
            throw new AssertionError("no terminal started with " + TerminalProfiles.preferred().name);
        }
        TerminalSession s = onEdt(() -> panel.sessions().get(0));
        // type once the prompt shows (note: the marker text is also part of the folder path in the prompt)
        long ready = System.currentTimeMillis() + 30_000;
        while (System.currentTimeMillis() < ready && !s.screenText().contains(b.getName())) {
            Thread.sleep(200);
        }
        Thread.sleep(500);
        String nl = TerminalProfiles.isWindows() ? "\r" : "\n";
        long sent = System.currentTimeMillis();
        s.send("echo vscodelook-" + "e2e" + nl);
        s.send((TerminalProfiles.isWindows() ? "cd" : "pwd") + nl);
        File probe = new File(b, "vscodelook-e2e.txt");
        s.send((TerminalProfiles.isWindows() ? "type nul > " : "touch ") + probe.getName() + nl);
        long end = System.currentTimeMillis() + 120_000;
        while (System.currentTimeMillis() < end && !s.screenText().lines().anyMatch(l -> l.trim().equals("vscodelook-e2e"))) {
            Thread.sleep(200);
        }
        long took = System.currentTimeMillis() - sent;
        if (took > 5_000) {
            throw new AssertionError("output after " + took + " ms; " + s.state());
        }
        String screen = s.screenText();
        if (!screen.lines().anyMatch(l -> l.trim().equals("vscodelook-e2e")) || !screen.contains(b.getAbsolutePath())) {
            snapshotRaw("screenshot-terminal.png");
            String focus = onEdt(() -> String.valueOf(java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner()));
            throw new AssertionError(s.profile.command + " " + s.state() + " commandRan=" + probe.isFile()
                    + " focus=" + focus.substring(0, Math.min(160, focus.length())) + " screen:\n" + screen);
        }
        return true;
    }

    public Boolean terminalSplit() throws Exception {
        TerminalPanel panel = onEdt(TerminalPanel::get);
        if (onEdt(() -> panel.sessions().isEmpty())) {
            return null;
        }
        onEdt(() -> {
            panel.split();
            return null;
        });
        if (!waitFor(() -> panel.sessions().size() == 2 && panel.groups.size() == 1)) {
            throw new AssertionError("split: " + panel.sessions().size() + " terminals in " + panel.groups.size() + " groups");
        }
        onEdt(() -> {
            panel.rename(panel.sessions().get(1), "build");
            return null;
        });
        boolean renamed = onEdt(() -> "build".equals(panel.sessions().get(1).title));
        onEdt(() -> {
            TerminalPanel.toggle(); // hide
            return null;
        });
        boolean hidden = waitFor(() -> !panel.isOpened());
        onEdt(() -> {
            TerminalPanel.toggle(); // show again
            return null;
        });
        boolean back = waitFor(() -> panel.isOpened() && panel.sessions().size() == 2);
        return renamed && hidden && back;
    }

    public Boolean terminalOpenIn() throws Exception {
        File b = projectB();
        if (b == null) {
            return null;
        }
        TerminalPanel panel = onEdt(TerminalPanel::get);
        waitFor(() -> panel.sessions().isEmpty()); // the shells of the step before have ended
        int before = onEdt(() -> panel.sessions().size());
        TerminalPanel.openIn(b);
        boolean opened = waitFor(() -> panel.sessions().size() == before + 1
                && b.equals(panel.sessions().get(panel.sessions().size() - 1).cwd));
        // named like its project, with the shell in use
        String name = onEdt(() -> panel.labels().get(panel.labels().size() - 1));
        onEdt(() -> {
            panel.sessions().get(panel.sessions().size() - 1).send("powershell -NoLogo -NoProfile\r");
            return null;
        });
        String inner = !TerminalProfiles.isWindows() ? name : waitForValue(() -> onEdt(() -> panel.labels().get(panel.labels().size() - 1)),
                l -> l.endsWith("(Windows PowerShell)"));
        snapshot("terminal-name.png");
        if (!name.startsWith("b 1 (") || TerminalProfiles.isWindows() && !inner.equals("b 1 (Windows PowerShell)")) {
            throw new AssertionError("terminal name: " + name + ", with PowerShell started in it: " + inner);
        }
        boolean actions = FileUtil.getConfigFile("Loaders/folder/any/Actions/io-github-chris2011-netbeans-plugins-vscodelook-OpenFolderInTerminal.shadow") != null
                && FileUtil.getConfigFile("Projects/Actions/io-github-chris2011-netbeans-plugins-vscodelook-OpenProjectInTerminal.shadow") != null;
        onEdt(() -> {
            panel.killAll();
            panel.close();
            return null;
        });
        if (!opened || !actions) {
            throw new AssertionError("opened=" + opened + " actions=" + actions);
        }
        return true;
    }

    /** Terminal look: text cursor over the terminal, cells on the panel's color, icons in the tool bar. */
    public Boolean terminalLook() throws Exception {
        TerminalPanel panel = onEdt(TerminalPanel::get);
        onEdt(() -> {
            panel.newTerminal(TerminalProfiles.preferred(), new java.io.File(System.getProperty("java.io.tmpdir")));
            return null;
        });
        if (!waitFor(() -> !panel.sessions().isEmpty())) {
            return false;
        }
        String report = onEdt(() -> {
            com.jediterm.terminal.ui.JediTermWidget w = (com.jediterm.terminal.ui.JediTermWidget) panel.sessions().get(0).component;
            boolean cursor = w.getTerminalPanel().getCursor().getType() == java.awt.Cursor.TEXT_CURSOR;
            boolean sameColor = w.getTerminalPanel().getBackground().equals(w.getBackground());
            long icons = java.util.Arrays.stream(panel.toolButtons()).filter(b -> b.getIcon() != null && b.getIcon().getIconWidth() >= 16).count();
            panel.killAll();
            panel.close();
            return cursor + " " + sameColor + " " + icons;
        });
        if (!report.equals("true true 4")) {
            throw new AssertionError("cursor, same color, icons: " + report);
        }
        return true;
    }
}
