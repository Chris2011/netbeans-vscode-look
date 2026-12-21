package io.github.chris2011.netbeans.plugins.vscodelook.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.Cursor;
import java.awt.Point;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenuItem;
import org.junit.Test;

public class HandCursorTest {

    @Test
    public void handOverButtonsAndRowsOnly() {
        JButton button = new JButton("b");
        assertTrue(HandCursor.clickable(button, new Point(1, 1)));
        button.setEnabled(false);
        assertFalse(HandCursor.clickable(button, new Point(1, 1)));
        assertFalse(HandCursor.clickable(new JMenuItem("m"), new Point(1, 1)));
        assertFalse(HandCursor.clickable(new JLabel("l"), new Point(1, 1)));

        JList<String> list = new JList<>(new String[] {"a", "b"});
        list.setSize(100, 200);
        list.doLayout();
        int h = list.getCellBounds(0, 0).height;
        assertTrue(HandCursor.clickable(list, new Point(5, 1)));
        assertFalse("below the rows", HandCursor.clickable(list, new Point(5, 2 * h + 5)));
    }

    @Test
    public void takesBackOnlyItsOwn() {
        JList<String> list = new JList<>(new String[] {"a"});
        list.setSize(100, 200);
        HandCursor.update(list, new Point(5, 1));
        assertTrue(HandCursor.shows(list));
        HandCursor.update(list, new Point(5, 150));
        assertEquals(Cursor.DEFAULT_CURSOR, list.getCursor().getType());

        JButton own = new JButton("b");
        own.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        HandCursor.update(own, new Point(1, 1));
        assertEquals("a cursor of its own stays", Cursor.MOVE_CURSOR, own.getCursor().getType());
    }
}
