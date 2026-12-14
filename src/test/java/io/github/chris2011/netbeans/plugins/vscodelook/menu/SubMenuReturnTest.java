package io.github.chris2011.netbeans.plugins.vscodelook.menu;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.MenuElement;
import org.junit.Test;

/** The way back from a submenu: which mouse moves are held (SPEC.md 2k). */
public class SubMenuReturnTest {

    @Test
    public void heldOnlyInAParentMenuWhileItsSubmenuIsOpen() {
        JMenuBar bar = new JMenuBar();
        JMenu file = new JMenu("File");
        JMenu recent = new JMenu("Recent");
        JMenuItem open = new JMenuItem("Open");
        JMenuItem old = new JMenuItem("old.txt");
        file.add(recent);
        file.add(open);
        recent.add(old);
        bar.add(file);
        JPopupMenu filePopup = file.getPopupMenu();
        JPopupMenu recentPopup = recent.getPopupMenu();
        MenuElement[] submenuOpen = {bar, file, filePopup, recent, recentPopup};
        assertTrue("passing another item of the parent menu", SubMenuReturn.holds(open, submenuOpen));
        assertFalse("on the item that opened the submenu", SubMenuReturn.holds(recent, submenuOpen));
        assertFalse("inside the open submenu itself", SubMenuReturn.holds(old, submenuOpen));
        MenuElement[] noSubmenu = {bar, file, filePopup, open};
        assertFalse("no submenu open: normal", SubMenuReturn.holds(open, noSubmenu));
        assertFalse("outside menus", SubMenuReturn.holds(new javax.swing.JButton(), submenuOpen));
    }
}
