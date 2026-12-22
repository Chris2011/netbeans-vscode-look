package io.github.chris2011.netbeans.plugins.vscodelook.options;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.SettingsRegistry;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import javax.swing.JCheckBox;
import javax.swing.SwingUtilities;
import org.junit.After;
import org.junit.Test;

/** The settings page (SPEC.md 2e.3): category tree, search across categories, modified marker, apply and reset. */
public class SettingsPageTest {

    @After
    public void tearDown() throws Exception {
        Settings.prefs().clear();
    }

    @Test
    public void pagesEditApplyReset() throws Exception {
        int[] changes = {0};
        List<AllOptions.Page> pages = VSCodeLookOptions.pages();
        assertEquals("a page for each category", SettingsRegistry.CATEGORIES.size(), pages.size());
        assertEquals("the search of the dialog finds a setting by its text", List.of("Keyboard"),
                pages.stream().filter(p -> p.matches("twice")).map(p -> p.title).collect(java.util.stream.Collectors.toList()));

        SettingsPage page = edt(() -> new SettingsPage(List.of("sideBar"), Map.of(), () -> changes[0]++));
        assertEquals("only the settings of its category", SettingsRegistry.inCategory("sideBar").size(), page.rows().size());
        // edit: pending until applied, the row gets the reset button
        SettingRow hover = page.rows().get(Settings.MULTIPLE_VIEWS);
        edt(() -> {
            ((JCheckBox) hover.editorHolder.getComponent(0)).doClick();
            return null;
        });
        assertTrue(page.isChanged());
        assertTrue(changes[0] > 0);
        assertFalse("not yet applied", Settings.multipleViews());
        assertTrue(edt(hover.resetButton::isVisible));
        edt(() -> {
            page.apply();
            return null;
        });
        assertTrue(Settings.multipleViews());
        assertFalse(page.isChanged());

        // reset to default, applied: the key is gone again
        edt(() -> {
            hover.resetButton.doClick();
            page.apply();
            return null;
        });
        assertFalse(Settings.multipleViews());
        assertFalse(edt(hover.resetButton::isVisible));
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
