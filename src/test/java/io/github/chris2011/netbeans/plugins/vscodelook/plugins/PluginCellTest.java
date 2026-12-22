package io.github.chris2011.netbeans.plugins.vscodelook.plugins;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.Point;
import java.awt.Rectangle;
import javax.swing.JList;
import org.junit.Test;

public class PluginCellTest {

    /** A disabled plugin is dimmer than an enabled one, and its action is not: a click on it turns the plugin on. */
    @Test
    public void disabledIsDim() {
        JList<PluginModel.Entry> list = new JList<>();
        list.setBackground(Color.BLACK);
        list.setForeground(Color.WHITE);
        list.setSelectionBackground(Color.BLACK);
        list.setSelectionForeground(Color.WHITE);
        PluginCell cell = new PluginCell();
        for (boolean selected : new boolean[] {false, true}) {
            cell.getListCellRendererComponent(list, entry("On", "1.0", null), 0, selected, false);
            Color name = cell.nameLabel.getForeground(), text = cell.descriptionLabel.getForeground(), action = cell.actionLabel.getForeground();
            cell.getListCellRendererComponent(list, new PluginModel.Entry("Off", "Off", "Text", "", "1.0", null, false, null), 0, selected, false);
            assertEquals(Color.WHITE, name);
            assertEquals(new Color(179, 179, 179), cell.nameLabel.getForeground());
            assertTrue(cell.descriptionLabel.getForeground().getGreen() < text.getGreen());
            assertEquals(action, cell.actionLabel.getForeground());
            cell.getListCellRendererComponent(list, entry("New", null, "1.0"), 0, selected, false);
            assertEquals(name, cell.nameLabel.getForeground());
        }
    }

    private static PluginModel.Entry entry(String name, String installed, String available) {
        return new PluginModel.Entry(name, name, "Text", "Editing", installed, available, true, null);
    }

    /** Hand cursor and click: only on a row's action, not on its name, not beside rows without one or below the list. */
    @Test
    public void actionRow() {
        JList<PluginModel.Entry> list = new JList<>(new PluginModel.Entry[] {
            entry("Update", "1.0", "2.0"), entry("Current", "1.0", "1.0"), entry("New", null, "1.0")});
        list.setCellRenderer(new PluginCell());
        list.setSize(300, list.getPreferredSize().height + 50);
        int[] expected = {0, -1, 2};
        for (int i = 0; i < expected.length; i++) {
            Rectangle r = list.getCellBounds(i, i);
            int y = r.y + r.height / 2;
            assertEquals(expected[i], PluginCell.actionRow(list, new Point(280, y)));
            assertEquals(-1, PluginCell.actionRow(list, new Point(50, y)));
        }
        assertEquals(-1, PluginCell.actionRow(list, new Point(280, list.getHeight() - 5)));
    }
}
