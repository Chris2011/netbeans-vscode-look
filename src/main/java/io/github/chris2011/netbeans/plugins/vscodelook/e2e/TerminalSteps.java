package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows;
import io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalPanel;
import io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalProfiles;
import io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalSession;
import io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalWindow;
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

    /** The card of a terminal (VS Code's hover): PID, command line, shell integration, the two links. */
    public Boolean terminalCard() throws Exception {
        TerminalPanel panel = onEdt(TerminalPanel::get);
        if (onEdt(() -> panel.sessions().isEmpty())) {
            return null;
        }
        TerminalSession s = onEdt(() -> panel.sessions().get(0));
        String texts = onEdt(() -> {
            io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalCard.show(panel, s, new java.awt.Rectangle(40, 10, 120, 20));
            javax.swing.JComponent card = io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalCard.shown();
            StringBuilder out = new StringBuilder();
            for (String n : new String[] {"name", "pid", "command", "integration"}) {
                java.awt.Component c = ToastSteps.named(card, "terminal.card." + n);
                out.append(c instanceof javax.swing.JLabel ? ((javax.swing.JLabel) c).getText() : "(no " + n + ")").append('|');
            }
            return out.toString();
        });
        // a picture of the card (it goes at once while the mouse is elsewhere)
        java.awt.image.BufferedImage picture = onEdt(() -> {
            javax.swing.JComponent card = io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalCard.content(s);
            java.awt.Dimension d = card.getPreferredSize();
            java.awt.image.BufferedImage i = new java.awt.image.BufferedImage(d.width, d.height, java.awt.image.BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D g = i.createGraphics();
            card.setSize(d);
            layOut(card);
            card.printAll(g);
            g.dispose();
            return i;
        });
        javax.imageio.ImageIO.write(picture, "png", new File(new File(System.getProperty(E2EScenario.PROP)).getParentFile(),
                "terminal-card.png"));
        String[] dialogs = new String[2];
        for (int i = 0; i < 2; i++) {
            String link = i == 0 ? "terminal.card.environment" : "terminal.card.details";
            int at = i;
            onEdt(() -> {
                if (io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalCard.shown() == null) {
                    io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalCard.show(panel, s, new java.awt.Rectangle(40, 10, 120, 20));
                }
                java.awt.Component l = ToastSteps.named(io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalCard.shown(), link);
                l.dispatchEvent(new java.awt.event.MouseEvent(l, java.awt.event.MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0,
                        2, 2, 1, false, java.awt.event.MouseEvent.BUTTON1));
                return null;
            });
            waitFor(() -> {
                java.awt.Dialog d = io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalCard.lastDialog();
                return d != null && d.isShowing();
            });
            dialogs[at] = onEdt(() -> {
                java.awt.Dialog d = io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalCard.lastDialog();
                java.awt.Component t = d == null ? null : ToastSteps.named(d, "terminal.card.text");
                String text = t instanceof javax.swing.text.JTextComponent ? ((javax.swing.text.JTextComponent) t).getText() : "(no dialog)";
                if (d != null) {
                    d.dispose();
                }
                return text;
            });
        }
        onEdt(() -> {
            io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalCard.hide();
            return null;
        });
        String pid = "Process ID (PID): " + s.pid;
        if (!texts.contains(pid) || !texts.contains("Command line: " + s.commandLine()) || s.commandLine().isEmpty()
                || !texts.contains("Shell integration: ") || !dialogs[0].contains("TERM_PROGRAM=netbeans-vscode-look")
                || !dialogs[1].contains("Processes (PID, program):") || !dialogs[1].contains("  " + s.pid + " ")) {
            throw new AssertionError("card " + texts + " environment [" + dialogs[0] + "] details [" + dialogs[1] + "]");
        }
        return true;
    }

    private static void layOut(java.awt.Container c) {
        c.doLayout();
        for (java.awt.Component child : c.getComponents()) {
            if (child instanceof java.awt.Container) {
                layOut((java.awt.Container) child);
            }
        }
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
        // one in each menu: of a folder and a project not under Tools, too
        String actions = onEdt(() -> terminalActions("Loaders/folder/any/Actions", b) + terminalActions("Projects/Actions", b)
                + terminalActions("UI/ToolActions/Files", b) + terminalActions("UI/ToolActions/Files", new File(b, "pom.xml")));
        onEdt(() -> {
            panel.killAll();
            panel.close();
            return null;
        });
        if (!opened || !"[Open in Terminal][Open in Terminal][][Open in Terminal]".equals(actions)) {
            throw new AssertionError("opened=" + opened + " actions=" + actions);
        }
        return true;
    }

    /** The commands with a terminal a menu shows for a file. */
    private static String terminalActions(String menu, File f) throws Exception {
        org.openide.nodes.Node node = org.openide.loaders.DataObject.find(FileUtil.toFileObject(f)).getNodeDelegate();
        java.util.List<String> out = new java.util.ArrayList<>();
        for (javax.swing.Action a : org.openide.util.Utilities.actionsForPath(menu)) {
            javax.swing.Action of = a instanceof org.openide.util.ContextAwareAction
                    ? ((org.openide.util.ContextAwareAction) a).createContextAwareInstance(org.openide.util.lookup.Lookups.singleton(node)) : a;
            if (of != null && String.valueOf(of.getValue(javax.swing.Action.NAME)).contains("Terminal") && of.isEnabled()) {
                out.add(String.valueOf(of.getValue(javax.swing.Action.NAME)));
            }
        }
        return out.toString();
    }

    /** NetBeans' "Open in Terminal" in the main window: our terminal, not NetBeans' window. */
    public Boolean netBeansAction() throws Exception {
        File b = projectB();
        if (b == null) {
            return null;
        }
        TerminalPanel panel = onEdt(TerminalPanel::get);
        int before = onEdt(() -> panel.sessions().size());
        boolean enabled = onEdt(() -> {
            org.openide.nodes.Node node = org.openide.loaders.DataObject.find(FileUtil.toFileObject(new File(b, "pom.xml"))).getNodeDelegate();
            javax.swing.Action a = ((org.openide.util.ContextAwareAction) FileUtil.getConfigObject(
                    "Actions/Window/org-netbeans-modules-dlight-terminal-action-OpenInTerminalAction.instance", javax.swing.Action.class))
                    .createContextAwareInstance(org.openide.util.lookup.Lookups.singleton(node));
            a.actionPerformed(new java.awt.event.ActionEvent(node, 0, ""));
            return a.isEnabled();
        });
        boolean opened = waitFor(() -> panel.sessions().size() == before + 1
                && b.equals(panel.sessions().get(before).cwd) && panel.isOpened());
        boolean netbeans = onEdt(() -> {
            org.openide.windows.TopComponent tc = org.openide.windows.WindowManager.getDefault().findTopComponent("TerminalContainerTopComponent");
            return tc != null && tc.isOpened();
        });
        onEdt(() -> {
            panel.killAll();
            panel.close();
            return null;
        });
        if (!enabled || !opened || netbeans) {
            throw new AssertionError("enabled " + enabled + ", ours " + opened + ", NetBeans' window " + netbeans);
        }
        return true;
    }

    /** Two terminals side by side in the main window, one in a window of its own; the next start has to show them. */
    public Boolean forNextStart() throws Exception {
        File b = projectB();
        if (b == null) {
            return null;
        }
        TerminalPanel panel = onEdt(TerminalPanel::get);
        onEdt(() -> {
            panel.newTerminal(TerminalProfiles.preferred(), b);
            return null;
        });
        waitFor(() -> panel.sessions().size() == 1);
        onEdt(() -> {
            panel.split();
            return null;
        });
        waitFor(() -> panel.sessions().size() == 2);
        TerminalSession first = onEdt(() -> panel.sessions().get(0));
        waitFor(() -> first.screenText().contains(b.getName()));
        onEdt(() -> {
            panel.rename(panel.sessions().get(1), "server");
            first.send("echo kept-over-" + "restart" + (TerminalProfiles.isWindows() ? "\r" : "\n"));
            return null;
        });
        boolean printed = waitFor(() -> first.screenText().lines().anyMatch(l -> l.trim().equals("kept-over-restart")));

        TerminalPanel other = onEdt(() -> panelOfWindow(null));
        onEdt(() -> {
            ProjectWindows.openEmpty();
            return null;
        });
        waitFor(() -> panelOfWindow(other) != null);
        TerminalPanel own = onEdt(() -> panelOfWindow(other));
        onEdt(() -> {
            own.newTerminal(TerminalProfiles.preferred(), b);
            return null;
        });
        return printed && waitFor(() -> own.sessions().size() == 1) && onEdt(() -> panel.sessions().size() == 2);
    }

    /** The terminals of a project window, not {@code but}; null while there is none. */
    private static TerminalPanel panelOfWindow(TerminalPanel but) {
        for (java.awt.Window w : java.awt.Window.getWindows()) {
            ProjectScope scope = w.isShowing() ? ProjectScope.of(w) : null;
            if (scope != null && scope.host() != null && scope.host().terminal() != but) {
                return scope.host().terminal();
            }
        }
        return null;
    }

    public Boolean fromLastStart() throws Exception {
        File b = projectB();
        TerminalPanel panel = onEdt(() -> ((TerminalWindow) org.openide.windows.WindowManager.getDefault() // the project window may be in front
                .findTopComponent(TerminalWindow.ID)).panel);
        waitFor(() -> panel.sessions().size() == 2 && panel.isOpened());
        waitFor(() -> panelOfWindow(null) != null && panelOfWindow(null).sessions().size() == 1);
        TerminalPanel own = onEdt(() -> panelOfWindow(null));
        String report = onEdt(() -> panel.labels() + " groups " + panel.groups.size() + (panel.listWidth() > 220 ? " wide list" : "") + " shown " + panel.isOpened()
                + (panel.sessions().stream().allMatch(s -> b.equals(s.cwd)) ? "" : " other folders")
                + (own == null ? " none in the project window" : " project window " + own.sessions().size()));
        TerminalSession first = onEdt(() -> panel.sessions().isEmpty() ? null : panel.sessions().get(0));
        // the output of the last session above the prompt of a shell that works
        boolean alive = first != null && waitFor(() -> first.screenText().contains(b.getName()));
        String text = first == null ? "" : history(first);
        onEdt(() -> {
            if (first != null) {
                ((com.jediterm.terminal.ui.JediTermWidget) first.component).getTerminalPanel().getVerticalScrollModel().setValue(-8);
            }
            return null;
        });
        Thread.sleep(500);
        snapshot("terminal-restored.png");
        onEdt(() -> {
            panel.killAll();
            panel.close();
            ProjectWindows.windows().keySet().forEach(ProjectWindows::closeWindow);
            return null;
        });
        if (!report.startsWith("[b 1 (") || !report.contains(", server (") || !report.endsWith("groups 1 shown true project window 1")
                || !alive || !text.lines().anyMatch(l -> l.trim().equals("kept-over-restart"))) {
            throw new AssertionError(report + ", shell " + alive + ", above the screen:\n" + text);
        }
        return true;
    }

    private static String history(TerminalSession s) {
        StringBuilder out = new StringBuilder();
        ((com.jediterm.terminal.ui.JediTermWidget) s.component).getTerminalTextBuffer().getHistoryLinesStorage()
                .forEach(l -> out.append(l.getText()).append('\n'));
        return out.toString();
    }

    /** Terminal look: text cursor over the terminal, cells on the panel's color, icons in the tool bar. */
    public Boolean terminalLook() throws Exception {
        TerminalPanel panel = onEdt(TerminalPanel::get);
        onEdt(() -> {
            panel.killAll(); // those of the step before: else the new one is not waited for, and starts after the killAll below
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
