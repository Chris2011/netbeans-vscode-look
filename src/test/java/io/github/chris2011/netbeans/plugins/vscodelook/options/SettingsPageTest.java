package io.github.chris2011.netbeans.plugins.vscodelook.options;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.SettingsRegistry;
import java.util.Map;
import java.util.concurrent.Callable;
import javax.swing.JCheckBox;
import javax.swing.SwingUtilities;
import javax.swing.tree.TreeModel;
import org.junit.After;
import org.junit.Test;

/** The settings page (SPEC.md 2e.3): category tree, search across categories, modified marker, apply and reset. */
public class SettingsPageTest {

    @After
    public void tearDown() throws Exception {
        Settings.prefs().clear();
    }

    @Test
    public void treeSearchEditApplyReset() throws Exception {
        int[] changes = {0};
        SettingsPage page = edt(() -> new SettingsPage(Map.of(), () -> changes[0]++));
        TreeModel tree = edt(() -> page.view.categoryTree.getModel());
        assertEquals(SettingsRegistry.CATEGORIES.size(), tree.getChildCount(tree.getRoot()));

        // search across categories: only "Shift Shift" (Keyboard) stays
        edt(() -> {
            page.filter("twice");
            return null;
        });
        long visible = edt(() -> page.rows().values().stream().filter(java.awt.Component::isVisible).count());
        assertEquals(1, visible);
        assertTrue(edt(() -> page.rows().get(Settings.KEYS_SHIFT_SHIFT).isVisible()));

        // edit: pending until applied, the row gets the reset button
        SettingRow hover = page.rows().get(Settings.MULTIPLE_VIEWS);
        edt(() -> {
            page.filter("");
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
