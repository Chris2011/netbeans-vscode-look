package io.github.chris2011.netbeans.plugins.vscodelook.palette;

import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.function.BooleanSupplier;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import org.junit.After;
import org.junit.Assume;
import org.junit.Test;

/** A search that hangs (the Java index while NetBeans scans) must not keep Ctrl+Shift+P from showing the commands. */
public class PaletteQueueTest {

    private JFrame owner;

    @After
    public void clean() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            if (Palette.current() != null) {
                Palette.current().close();
            }
            if (owner != null) {
                owner.dispose();
            }
        });
        Palette.providers = null;
    }

    /** Blocks like a query of the Java index during a scan: it does not look at "cancelled". */
    private static final class Hanging implements PaletteItem.Provider {
        @Override
        public String group() {
            return "Java Types";
        }

        @Override
        public char prefix() {
            return '#';
        }

        @Override
        public boolean everywhere() {
            return true;
        }

        @Override
        public List<PaletteItem> search(String query, int limit, BooleanSupplier cancelled) {
            try {
                Thread.sleep(4000);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            return List.of();
        }
    }

    private static final class Commands implements PaletteItem.Provider {
        @Override
        public String group() {
            return "Commands";
        }

        @Override
        public char prefix() {
            return '>';
        }

        @Override
        public boolean everywhere() {
            return false;
        }

        @Override
        public List<PaletteItem> search(String query, int limit, BooleanSupplier cancelled) {
            return List.of(new PaletteItem(group(), "File: Open Project", "", "", 0, null, List.of()));
        }
    }

    @Test
    public void commandsShowWhileAnEarlierSearchHangs() throws Exception {
        Assume.assumeFalse("needs a display", java.awt.GraphicsEnvironment.isHeadless());
        Palette.providers = List.of(new Hanging(), new Commands());
        SwingUtilities.invokeAndWait(() -> {
            owner = new JFrame();
            owner.setBounds(0, 0, 900, 600);
            Palette.open(Palette.Mode.EVERYWHERE, owner);
            Palette.current().field.setText("Foo"); // Shift Shift, typing: the Java index hangs
        });
        Thread.sleep(300);
        SwingUtilities.invokeAndWait(() -> Palette.open(Palette.Mode.COMMANDS, owner)); // then Ctrl+Shift+P
        long end = System.currentTimeMillis() + 1500;
        boolean shown = false;
        while (!shown && System.currentTimeMillis() < end) {
            Thread.sleep(50);
            Object[] rows = new Object[1];
            SwingUtilities.invokeAndWait(() -> rows[0] = Palette.current() == null ? List.of() : Palette.current().rows());
            shown = ((List<?>) rows[0]).stream().anyMatch(r -> r instanceof PaletteItem);
        }
        assertTrue("the commands wait for the hanging search", shown);
    }
}
