package io.github.chris2011.netbeans.plugins.vscodelook.palette;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.awt.GraphicsEnvironment;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import javax.swing.SwingUtilities;
import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

/**
 * The real palette popup with fake providers (SPEC.md 2b): typing filters in sections, prefixes select providers,
 * Enter runs the first action, the right arrow lists all actions, Escape goes back and closes.
 */
public class PaletteE2ETest {

    private final AtomicReference<String> ran = new AtomicReference<>();
    private List<PaletteItem.Provider> original;

    private PaletteItem.Provider fake(String group, char prefix, boolean everywhere, String... labels) {
        return new PaletteItem.Provider() {
            @Override
            public String group() {
                return group;
            }

            @Override
            public char prefix() {
                return prefix;
            }

            @Override
            public boolean everywhere() {
                return everywhere;
            }

            @Override
            public List<PaletteItem> search(String query, int limit, BooleanSupplier cancelled) {
                List<PaletteItem> all = new ArrayList<>();
                for (String l : labels) {
                    all.add(new PaletteItem(group, l, "", "", 0, null, List.of(
                            new PaletteItem.Action("Run", () -> ran.set(group + ":" + l)),
                            new PaletteItem.Action("Copy", () -> ran.set("copy:" + l)))));
                }
                return query.isEmpty() ? List.of() : PaletteProviders.filter(all, query.toLowerCase(Locale.ROOT), limit);
            }
        };
    }

    @Before
    public void setUp() {
        Assume.assumeFalse("needs a display", GraphicsEnvironment.isHeadless());
        original = Palette.providers;
        Palette.providers = List.of(
                fake("Files", (char) 0, true, "ActivityBar.java", "pom.xml"),
                fake("Commands", '>', true, "Edit: Copy", "Project: Open Project"));
    }

    @After
    public void tearDown() throws Exception {
        Palette.providers = original;
        edt(() -> {
            if (Palette.current() != null) {
                Palette.current().close();
            }
            return null;
        });
    }

    @Test
    public void typeFilterRunAndSubActions() throws Exception {
        edt(() -> {
            Palette.open(Palette.Mode.EVERYWHERE);
            Palette.current().field.setText("p");
            return null;
        });
        assertTrue("everywhere shows both sections", waitFor(() -> rows().contains("Files") && rows().contains("Commands")));

        edt(() -> {
            Palette.current().field.setText(">copy");
            return null;
        });
        assertTrue("prefix > shows only commands", waitFor(() -> rows().equals(List.of("Commands", "Edit: Copy"))));

        edt(() -> {
            Palette.current().runSelected(true); // more actions
            return null;
        });
        assertEquals(List.of("Actions for Edit: Copy", "Run", "Copy"), rows());

        edt(() -> {
            Palette.current().list.setSelectedIndex(2);
            Palette.current().runSelected(false);
            return null;
        });
        assertTrue(waitFor(() -> "copy:Edit: Copy".equals(ran.get())));
        assertNull("running closes the palette", edt(Palette::current));
    }

    @Test
    public void commandModeStartsWithPrefixAndCaretBehindIt() throws Exception {
        String state = edt(() -> {
            Palette.open(Palette.Mode.COMMANDS);
            javax.swing.JTextField f = Palette.current().field;
            return f.getText() + "|" + f.getCaretPosition() + "|" + f.getSelectionStart() + "-" + f.getSelectionEnd();
        });
        assertEquals("> |2|2-2", state);
    }

    @Test
    public void filesModeUsesOnlyTheFileProviderAndEnterRuns() throws Exception {
        edt(() -> {
            Palette.open(Palette.Mode.FILES);
            Palette.current().field.setText("pom");
            return null;
        });
        assertTrue(waitFor(() -> rows().equals(List.of("Files", "pom.xml"))));
        edt(() -> {
            Palette.current().runSelected(false);
            return null;
        });
        assertTrue(waitFor(() -> "Files:pom.xml".equals(ran.get())));
    }

    @Test
    public void settingsAreTogglesThatSwitchInPlace() throws Exception {
        int[] state = {0};
        PaletteItem.Toggle three = new PaletteItem.Toggle(List.of("Ask", "This Window", "New Window"),
                () -> state[0], i -> state[0] = i);
        Palette.providers = List.of(new PaletteItem.Provider() {
            @Override
            public String group() {
                return "Preferences";
            }

            @Override
            public char prefix() {
                return '>';
            }

            @Override
            public boolean everywhere() {
                return true;
            }

            @Override
            public List<PaletteItem> search(String query, int limit, BooleanSupplier cancelled) {
                return List.of(PaletteItem.toggle(group(), "Open Project In", "", three, null));
            }
        });
        edt(() -> {
            Palette.open(Palette.Mode.COMMANDS);
            return null;
        });
        assertTrue(waitFor(() -> rows().contains("Open Project In")));
        edt(() -> {
            Palette.current().runSelected(false);
            return null;
        });
        assertEquals("Enter switches to the next state", 1, state[0]);
        assertTrue("and keeps the palette open", edt(() -> Palette.current() != null));
        edt(() -> {
            Palette.current().runSelected(false);
            Palette.current().runSelected(false);
            return null;
        });
        assertEquals("wraps around after the last state", 0, state[0]);
        edt(() -> {
            Palette.current().runSelected(true); // all actions: Switch + one per state
            return null;
        });
        assertEquals(List.of("Actions for Open Project In", "Switch", "Set: Ask", "Set: This Window", "Set: New Window"), rows());
    }

    private List<String> rows() {
        Palette p = Palette.current();
        List<String> names = new ArrayList<>();
        if (p != null) {
            for (Object r : p.rows()) {
                names.add(r instanceof PaletteItem ? ((PaletteItem) r).label : String.valueOf(r));
            }
        }
        return names;
    }

    private boolean waitFor(BooleanSupplier c) throws Exception {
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
