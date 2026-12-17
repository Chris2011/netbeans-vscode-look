package io.github.chris2011.netbeans.plugins.vscodelook.options;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import javax.swing.tree.TreeModel;
import org.junit.Test;
import org.netbeans.spi.options.OptionsPanelController;
import org.openide.util.HelpCtx;
import org.openide.util.Lookup;

/** The options dialog (SPEC.md 2e.3b): every page its own tree node, search, lazy controllers, apply and cancel. */
public class OptionsWindowTest {

    static final List<String> calls = new ArrayList<>();

    static final class Fake extends OptionsPanelController {
        final String name;
        private JLabel panel;

        Fake(String name) {
            this.name = name;
        }

        @Override
        public void update() {
            assertTrue("in the dialog before update", panel.getParent() != null); // NPE without getComponent, as real pages
            calls.add("update " + name);
        }

        @Override
        public void applyChanges() {
            calls.add("apply " + name);
        }

        @Override
        public void cancel() {
            calls.add("cancel " + name);
        }

        @Override
        public boolean isValid() {
            return true;
        }

        @Override
        public boolean isChanged() {
            return false;
        }

        @Override
        public JComponent getComponent(Lookup masterLookup) {
            panel = new JLabel(name);
            return panel;
        }

        @Override
        public HelpCtx getHelpCtx() {
            return null;
        }

        @Override
        public void addPropertyChangeListener(PropertyChangeListener l) {
        }

        @Override
        public void removePropertyChangeListener(PropertyChangeListener l) {
        }
    }

    private static AllOptions.Page page(String path, String title, String keywords) {
        return new AllOptions.Page(path, title, null, keywords, () -> new Fake(path));
    }

    @Test
    public void treeSearchLazyPagesApplyCancel() throws Exception {
        calls.clear();
        AllOptions.Page general = page("General", "General", "proxy browser");
        AllOptions.Page editor = page("Editor", "Editor", "");
        editor.pages.add(page("Editor/Formatting", "Formatting", "indent tabs"));
        editor.pages.add(page("Editor/CodeCompletion", "Code Completion", "auto popup"));
        OptionsWindow w = edt(() -> new OptionsWindow(List.of(general, editor)));

        TreeModel tree = edt(() -> w.view.tree.getModel());
        assertEquals(2, tree.getChildCount(tree.getRoot()));
        assertEquals("each page is a node of its own", 2, tree.getChildCount(tree.getChild(tree.getRoot(), 1)));
        assertEquals("only the first page is created", List.of("update General"), calls);

        edt(() -> {
            w.select("Editor");
            return null;
        });
        assertEquals("a category shows its first page", "Formatting", edt(() -> w.view.titleLabel.getText()));
        assertTrue(w.isShown("Editor/Formatting"));
        assertFalse(w.isShown("Editor/CodeCompletion"));

        edt(() -> {
            w.filter("popup");
            return null;
        });
        TreeModel filtered = edt(() -> w.view.tree.getModel());
        assertEquals(1, filtered.getChildCount(filtered.getRoot()));
        assertEquals("Code Completion", filtered.getChild(filtered.getChild(filtered.getRoot(), 0), 0).toString());
        assertEquals("the search shows the page it found", "Editor/CodeCompletion", edt(w::shownPath));

        calls.clear();
        edt(() -> {
            w.applyAll();
            w.select("Editor/Formatting");
            w.cancelAll();
            w.cancelAll();
            return null;
        });
        assertEquals("saved pages have nothing to cancel", List.of("apply General", "apply Editor/Formatting",
                "apply Editor/CodeCompletion"), calls);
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
