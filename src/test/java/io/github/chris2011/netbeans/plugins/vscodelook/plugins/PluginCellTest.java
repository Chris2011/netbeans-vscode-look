package io.github.chris2011.netbeans.plugins.vscodelook.plugins;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.LinkedHashSet;
import java.util.Set;
import javax.swing.JLabel;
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
            Color name = cell.nameLabel.getForeground(), text = cell.descriptionLabel.getForeground(), action = cell.switchLabel.getForeground();
            cell.getListCellRendererComponent(list, new PluginModel.Entry("Off", "Off", "Text", "", "1.0", null, false, null), 0, selected, false);
            assertEquals(Color.WHITE, name);
            assertEquals(new Color(179, 179, 179), cell.nameLabel.getForeground());
            assertTrue(cell.descriptionLabel.getForeground().getGreen() < text.getGreen());
            assertEquals(action, cell.switchLabel.getForeground());
            cell.getListCellRendererComponent(list, entry("New", null, "1.0"), 0, selected, false);
            assertEquals(name, cell.nameLabel.getForeground());
        }
    }

    private static PluginModel.Entry entry(String name, String installed, String available) {
        return new PluginModel.Entry(name, name, "Text", "Editing", installed, available, true, null);
    }

    /** Every installed plugin has Disable or Enable and Delete; what is not possible is there, but disabled. */
    @Test
    public void actions() {
        PluginModel.Entry fixed = entry("Fixed", "1.0", null), changed = entry("Changed", "1.0", "2.0");
        fixed.canDelete = false;
        changed.pending = true;
        PluginModel.Entry off = new PluginModel.Entry("Off", "Off", "Text", "", "1.0", null, false, null);
        JList<PluginModel.Entry> list = new JList<>(new PluginModel.Entry[] {
            entry("Update", "1.0", "2.0"), entry("New", null, "1.0"), fixed, off, changed});
        list.setCellRenderer(new PluginCell());
        list.setPrototypeCellValue(entry("Name", "1.0", "2.0"));
        list.setSize(300, list.getPreferredSize().height + 50);
        String[] expected = {"[Update, Disable, Delete]", "[Install]", "[Disable, (Delete)]", "[Enable, Delete]", "[Restart]"};
        for (int i = 0; i < expected.length; i++) {
            Rectangle r = list.getCellBounds(i, i);
            Set<String> found = new LinkedHashSet<>();
            for (int y = r.y; y < r.y + r.height; y++) {
                assertNull(PluginCell.actionAt(list, new Point(50, y)));
                for (int x = 150; x < 300; x++) {
                    JLabel l = PluginCell.actionAt(list, new Point(x, y));
                    if (l != null) {
                        found.add(l.isEnabled() ? l.getName() : "(" + l.getName() + ")");
                    }
                }
            }
            assertEquals(expected[i], found.toString());
        }
        assertNull(PluginCell.actionAt(list, new Point(280, list.getHeight() - 5)));
    }
}
