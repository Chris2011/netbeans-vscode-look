package io.github.chris2011.netbeans.plugins.vscodelook.terminal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.awt.GraphicsEnvironment;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.function.BooleanSupplier;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

/** The terminal panel with stand-in shells (SPEC.md 2c): new, split side by side, list, rename, kill. */
public class TerminalPanelE2ETest {

    private TerminalSession.Factory original;
    private final List<String> closed = new ArrayList<>();
    private TerminalPanel panel;

    @Before
    public void setUp() throws Exception {
        Assume.assumeFalse("needs a display", GraphicsEnvironment.isHeadless());
        original = TerminalSession.factory;
        TerminalSession.factory = (profile, cwd) -> new TerminalSession(profile, cwd, new JLabel(profile.name),
                () -> closed.add(profile.name), () -> "", text -> { });
        panel = edt(TerminalPanel::new);
    }

    @After
    public void tearDown() throws Exception {
        TerminalSession.factory = original;
        if (panel != null) {
            edt(() -> {
                panel.killAll();
                panel.close();
                return null;
            });
        }
    }

    @Test
    public void newSplitRenameKill() throws Exception {
        TerminalProfiles.Profile pwsh = new TerminalProfiles.Profile("pwsh", List.of("pwsh"), Map.of());
        File dir = new File(System.getProperty("java.io.tmpdir"));
        edt(() -> {
            panel.newTerminal(pwsh, dir);
            return null;
        });
        assertTrue(waitFor(() -> panel.sessions().size() == 1));
        assertEquals(1, panel.groups.size());

        edt(() -> {
            panel.split();
            return null;
        });
        assertTrue("split adds a terminal to the same group", waitFor(() -> panel.sessions().size() == 2));
        assertEquals(1, panel.groups.size());
        assertEquals(2, panel.groups.get(0).sessions.size());
        assertEquals(dir, panel.sessions().get(1).cwd);
        assertEquals("list shows both", 2, (int) edt(() -> panel.list.getModel().getSize()));

        edt(() -> {
            panel.newTerminal(pwsh, dir);
            return null;
        });
        assertTrue(waitFor(() -> panel.groups.size() == 2));

        TerminalSession first = panel.sessions().get(0);
        edt(() -> {
            panel.rename(first, "  build  ");
            return null;
        });
        assertEquals("build", first.title);

        edt(() -> {
            panel.kill(first);
            return null;
        });
        assertEquals(List.of("pwsh"), closed);
        assertEquals(2, panel.sessions().size());
        assertEquals("the group keeps the other split terminal", 1, panel.groups.get(0).sessions.size());
        assertSame(panel.sessions().get(panel.sessions().size() - 1), panel.focused());
    }

    /** "folder (shell)": the shell follows the profile and what is started in the terminal; the name stays. */
    @Test
    public void namedLikeTheFolderWithTheShellInUse() throws Exception {
        TerminalProfiles.Profile cmd = new TerminalProfiles.Profile("Command Prompt", List.of("C:\\Windows\\cmd.exe"), Map.of());
        TerminalProfiles.Profile bash = new TerminalProfiles.Profile("Git Bash", List.of("C:\\Git\\bin\\bash.exe"), Map.of());
        edt(() -> {
            panel.newTerminal(cmd, new File("/work/my-app"));
            return null;
        });
        assertTrue(waitFor(() -> panel.labels().equals(List.of("my-app (Command Prompt)"))));
        TerminalSession s = panel.sessions().get(0);
        s.programs = () -> List.of("C:\\Windows\\cmd.exe", "C:\\PowerShell\\7\\pwsh.exe", "C:\\git.exe");
        assertTrue(s.updateShell());
        assertEquals("my-app (PowerShell)", s.label());
        s.programs = () -> List.of("C:\\Windows\\cmd.exe", "C:\\node.exe");
        assertTrue("left again", s.updateShell());
        assertEquals("my-app (Command Prompt)", s.label());

        edt(() -> {
            panel.rename(s, "server");
            panel.switchShell(s, bash);
            return null;
        });
        assertTrue(waitFor(() -> panel.labels().equals(List.of("server (Git Bash)"))));
        assertEquals("the shell before has ended", List.of("Command Prompt"), closed);
        TerminalSession b = panel.sessions().get(0);
        b.programs = () -> List.of("C:\\Git\\bin\\bash.exe", "C:\\Git\\usr\\bin\\bash.exe");
        assertTrue("Git Bash runs bash in bash", !b.updateShell());
    }

    /** The terminals of a session in another panel, as after a restart: groups, names, folders, output, the selected one. */
    @Test
    public void backAfterARestart() throws Exception {
        List<List<String>> past = new java.util.concurrent.CopyOnWriteArrayList<>();
        TerminalSession.factory = (profile, cwd) -> {
            TerminalSession s = new TerminalSession(profile, cwd, new JLabel(profile.name), () -> { }, () -> "", text -> { });
            s.text = () -> List.of("output of " + s.title);
            s.past = past::add;
            return s;
        };
        TerminalProfiles.Profile shell = TerminalProfiles.preferred();
        edt(() -> {
            panel.newTerminal(shell, new File("/work/a"));
            return null;
        });
        assertTrue(waitFor(() -> panel.sessions().size() == 1));
        edt(() -> {
            panel.split();
            return null;
        });
        assertTrue(waitFor(() -> panel.sessions().size() == 2));
        edt(() -> {
            panel.newTerminal(shell, new File("/work/b"));
            return null;
        });
        assertTrue(waitFor(() -> panel.sessions().size() == 3));
        String json = edt(() -> {
            panel.rename(panel.sessions().get(1), "server");
            panel.list.setSelectedValue(panel.sessions().get(1), false);
            return org.json.simple.JSONValue.toJSONString(panel.state());
        });

        TerminalPanel next = edt(TerminalPanel::new);
        edt(() -> {
            next.restore((Map<?, ?>) org.json.simple.JSONValue.parse(json));
            return null;
        });
        assertTrue(waitFor(() -> next.sessions().size() == 3 && !next.isRestoring()));
        assertEquals(panel.labels(), next.labels());
        assertEquals(2, next.groups.size());
        assertEquals(2, next.groups.get(0).sessions.size());
        assertEquals(new File("/work/b"), next.sessions().get(2).cwd);
        assertSame(next.sessions().get(1), next.focused());
        assertEquals(List.of(List.of("output of a"), List.of("output of server"), List.of("output of b")), past);
        // shown only now: the list has its usual width
        javax.swing.JFrame frame = edt(() -> {
            javax.swing.JFrame f = new javax.swing.JFrame();
            f.add(next);
            f.setSize(900, 300);
            f.setVisible(true);
            return f;
        });
        assertTrue(waitFor(() -> next.list.getWidth() > 0 && next.list.getWidth() <= 220));
        // made wider by the user: stays with another terminal and in a window of another size
        try {
            edt(() -> {
                javax.swing.JSplitPane body = (javax.swing.JSplitPane) SwingUtilities.getAncestorOfClass(javax.swing.JSplitPane.class, next.list);
                java.awt.Component divider = ((javax.swing.plaf.basic.BasicSplitPaneUI) body.getUI()).getDivider();
                drag(divider, java.awt.event.MouseEvent.MOUSE_PRESSED, 0);
                drag(divider, java.awt.event.MouseEvent.MOUSE_DRAGGED, -150);
                drag(divider, java.awt.event.MouseEvent.MOUSE_RELEASED, body.isContinuousLayout() ? 0 : -150);
                return null;
            });
            assertTrue(waitFor(() -> next.list.getWidth() > 330));
            int wide = edt(next.list::getWidth);
            edt(() -> {
                next.list.setSelectedIndex(2);
                return null;
            });
            edt(() -> null);
            assertEquals("another terminal", wide, (int) edt(next.list::getWidth));
            edt(() -> {
                frame.setSize(1100, 300);
                return null;
            });
            assertTrue("a larger window", waitFor(() -> next.getWidth() > 1000 && next.list.getWidth() == wide));
        } finally {
            io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings.prefs().remove("terminal.listWidth");
        }
        edt(() -> {
            frame.dispose();
            next.killAll();
            return null;
        });
    }

    private static void drag(java.awt.Component divider, int id, int x) {
        divider.dispatchEvent(new java.awt.event.MouseEvent(divider, id, System.currentTimeMillis(),
                java.awt.event.InputEvent.BUTTON1_DOWN_MASK, x, 20, 1, false, java.awt.event.MouseEvent.BUTTON1));
    }

    private static boolean waitFor(BooleanSupplier c) throws Exception {
        long end = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < end) {
            if (edt(c::getAsBoolean)) {
                return true;
            }
            Thread.sleep(30);
        }
        return false;
    }

    private static <T> T edt(Callable<T> c) throws Exception {
        Object[] out = new Object[1];
        Exception[] err = new Exception[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                out[0] = c.call();
            } catch (Exception ex) {
                err[0] = ex;
            }
        });
        if (err[0] != null) {
            throw err[0];
        }
        @SuppressWarnings("unchecked")
        T t = (T) out[0];
        return t;
    }
}
