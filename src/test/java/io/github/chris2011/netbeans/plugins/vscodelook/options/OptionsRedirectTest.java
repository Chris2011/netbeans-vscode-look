package io.github.chris2011.netbeans.plugins.vscodelook.options;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.awt.CardLayout;
import java.awt.Color;
import java.util.List;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import org.junit.Test;

/** Our options dialog opens at the page the classic panel was asked for (SPEC.md 2e.3b). */
public class OptionsRedirectTest {

    private static AllOptions.Page page(String path, String title) {
        return new AllOptions.Page(path, title, null, "", () -> null);
    }

    private final AllOptions.Page general = page("General", "General");
    private final AllOptions.Page editor = page("Editor", "Editor");
    private final AllOptions.Page keymap = page("Keymaps", "Keymap");
    private final List<AllOptions.Page> categories = List.of(general, editor, keymap);

    /** Like NetBeans' panel: category labels on top, the category's component as a card below. */
    private final JPanel classic = new JPanel();
    private final JPanel cards = new JPanel(new CardLayout());
    private final JTabbedPane tabs = new JTabbedPane();

    private void build(String selected) {
        editor.pages.add(page("Editor/General", "General"));
        editor.pages.add(page("Editor/Formatting", "Formatting"));
        tabs.addTab("General", new JPanel());
        tabs.addTab("Formatting", new JPanel());
        cards.add(new JPanel(), "General");
        cards.add(tabs, "Editor");
        cards.add(new JPanel(), "Keymap");
        JPanel row = new JPanel();
        for (AllOptions.Page c : categories) {
            JLabel l = new JLabel(c.title, new ImageIcon(new byte[0]), JLabel.CENTER);
            l.setBackground(c.title.equals(selected) ? Color.BLUE : Color.WHITE);
            l.setBorder(c.title.equals(selected) ? new javax.swing.border.LineBorder(Color.BLUE)
                    : new javax.swing.border.EmptyBorder(2, 4, 2, 4)); // one object per label, as NetBeans does
            row.add(l);
        }
        classic.add(row);
        classic.add(cards);
        ((CardLayout) cards.getLayout()).show(cards, selected);
    }

    @Test
    public void aTabbedCategoryGivesItsTab() {
        build("Editor");
        tabs.setSelectedIndex(1);
        assertEquals("Editor/Formatting", OptionsRedirect.path(classic, categories));
        tabs.setSelectedIndex(0);
        assertEquals("not the category General", "Editor/General", OptionsRedirect.path(classic, categories));
    }

    @Test
    public void aCategoryWithoutTabsIsTheHighlightedOne() {
        build("Keymap");
        assertEquals("Keymaps", OptionsRedirect.path(classic, categories));
    }

    @Test
    public void nothingShownYet() {
        assertNull(OptionsRedirect.path(new JPanel(), categories));
    }
}
