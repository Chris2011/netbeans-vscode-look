package io.github.chris2011.netbeans.plugins.vscodelook.menu;

import io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteSearchBox;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.SwingUtilities;
import org.junit.Test;

/** Compact menu on/off: the burger and the normal menus take turns, other components stay. */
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

            BurgerMenu.Mode.apply(bar, true);
            assertTrue(burger.isVisible());
            assertFalse(file.isVisible());
            assertFalse(edit.isVisible());
            assertTrue("search box stays", box.isVisible());

            BurgerMenu.Mode.apply(bar, false);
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
            BurgerMenu.Mode.apply(bar, true);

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
}
