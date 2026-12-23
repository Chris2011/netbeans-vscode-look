package io.github.chris2011.netbeans.plugins.vscodelook.menu;

import io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteSearchBox;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.SwingUtilities;
import org.junit.Test;

/** The menus behind the burger, all in the bar, or as many as fit; other components stay. */
public class BurgerMenuTest {

    @Test
    public void burgerAndMenusTakeTurns() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JMenuBar bar = new JMenuBar();
            JMenu file = new JMenu("File");
            JMenu edit = new JMenu("Edit");
            BurgerMenu burger = new BurgerMenu();
            PaletteSearchBox box = new PaletteSearchBox();
            bar.add(burger);
            bar.add(file);
            bar.add(edit);
            bar.add(box);

            BurgerMenu.arrange(bar, Settings.MENU_BURGER);
            assertTrue(burger.isVisible());
            assertFalse(file.isVisible());
            assertFalse(edit.isVisible());
            assertTrue("search box stays", box.isVisible());

            BurgerMenu.arrange(bar, Settings.MENU_FULL);
            assertFalse(burger.isVisible());
            assertTrue(file.isVisible());
            assertTrue(edit.isVisible());
            assertTrue(box.isVisible());
        });
    }

    @Test
    public void openBurgerBorrowsTheMenusAndGivesThemBack() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JMenuBar bar = new JMenuBar();
            JMenu file = new JMenu("File");
            JMenu edit = new JMenu("Edit");
            BurgerMenu burger = new BurgerMenu();
            PaletteSearchBox box = new PaletteSearchBox();
            bar.add(burger);
            bar.add(file);
            bar.add(edit);
            bar.add(box);
            BurgerMenu.arrange(bar, Settings.MENU_BURGER);

            burger.fill();
            assertEquals(2, burger.getMenuComponentCount());
            assertTrue("shown inside the burger", file.isVisible());
            assertSame("the search box stays in the title bar", bar, box.getParent());
            assertSame(bar, burger.getParent());

            burger.restore();
            assertEquals(0, burger.getMenuComponentCount());
            assertSame(file, bar.getComponent(1));
            assertSame(edit, bar.getComponent(2));
            assertSame(box, bar.getComponent(3));
            assertFalse("hidden again in compact mode", file.isVisible());
        });
    }

    private static String shown(JMenuBar bar) {
        StringBuilder sb = new StringBuilder();
        for (java.awt.Component c : bar.getComponents()) {
            if (c.isVisible()) {
                sb.append(c instanceof BurgerMenu ? "…" : c instanceof JMenu ? ((JMenu) c).getText() : "[]").append(' ');
            }
        }
        return sb.toString().trim();
    }

    @Test
    public void asManyMenusAsFitBesideTheSearchBox() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JMenuBar bar = new JMenuBar();
            BurgerMenu more = new BurgerMenu();
            bar.add(more);
            for (String name : new String[] {"File", "Edit", "View", "Tools", "Help"}) {
                JMenu m = new JMenu(name);
                m.setPreferredSize(new java.awt.Dimension(50, 20));
                bar.add(m);
            }
            more.setPreferredSize(new java.awt.Dimension(30, 20));
            bar.add(new PaletteSearchBox());

            int box = PaletteSearchBox.boxWidth();
            bar.setSize(box + 2 * 170, 24); // 170 at the left of the box: the button and two menus
            BurgerMenu.arrange(bar, Settings.MENU_OVERFLOW);
            assertEquals("File Edit … []", shown(bar));

            more.fill();
            assertEquals("the others", 3, more.getMenuComponentCount());
            assertEquals("View", ((JMenu) more.getMenuComponent(0)).getText());
            assertEquals("File Edit … []", shown(bar));
            more.restore(); // arranges with the option, the burger here
            BurgerMenu.arrange(bar, Settings.MENU_OVERFLOW);
            assertEquals("File Edit … []", shown(bar));

            bar.setSize(box + 2 * 270, 24);
            BurgerMenu.arrange(bar, Settings.MENU_OVERFLOW);
            assertEquals("all fit, no button", "File Edit View Tools Help []", shown(bar));

            javax.swing.JLabel buttons = new javax.swing.JLabel("[]");
            buttons.setPreferredSize(new java.awt.Dimension(220, 20));
            bar.add(buttons); // at the right: the box keeps its width, 50 less are left for the menus
            bar.setSize(box + 2 * 170, 24);
            BurgerMenu.arrange(bar, Settings.MENU_OVERFLOW);
            assertEquals("File … [] []", shown(bar));
            bar.remove(buttons);

            bar.setSize(box, 24);
            BurgerMenu.arrange(bar, Settings.MENU_OVERFLOW);
            assertEquals("no room: all behind the button", "… []", shown(bar));
            more.fill();
            assertEquals("in their order", "File", ((JMenu) more.getMenuComponent(0)).getText());
            assertEquals(5, more.getMenuComponentCount());
        });
    }
}
