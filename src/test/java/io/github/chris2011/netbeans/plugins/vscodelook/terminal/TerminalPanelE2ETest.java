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
