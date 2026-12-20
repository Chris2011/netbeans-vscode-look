package io.github.chris2011.netbeans.plugins.vscodelook.viewmode;

import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.titlebar.ToolbarIcons;
import java.awt.Component;
import java.awt.Container;
import java.awt.Insets;
import java.awt.Window;
import java.util.prefs.PreferenceChangeListener;
import javax.swing.JTable;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * IntelliJ's Compact Mode: lower rows, tabs, menus and fields, smaller tool bar icons and activity bar, for small
 * screens. Rows, icons and activity bar switch at once, tabs, menus and fields with the next start: a new UI for every
 * component ({@link SwingUtilities#updateComponentTreeUI}) takes the line numbers and borders from NetBeans' editors.
 */
public final class CompactMode {

    public static final String KEY = "compactMode";
    private static final double FACTOR = 0.82;
    private static final String TREE = "Tree.rowHeight";
    private static final String TABLE = "Table.rowHeight";
    /** NetBeans' switch for the rows of its trees, which take their height from the font when first painted. */
    private static final String NODE_TREES = "nb.cellrenderer.fixedheight";
    private static final String[] HEIGHTS = {TREE, TABLE, "TabbedPane.tabHeight"};
    private static final String[] INSETS = {"MenuItem.margin", "Menu.margin", "CheckBoxMenuItem.margin",
        "RadioButtonMenuItem.margin", "Button.margin", "TextField.margin", "FormattedTextField.margin", "PasswordField.margin",
        "ComboBox.padding", "Spinner.padding", "ToolBar.borderMargins", "EditorTab.tabInsets", "ViewTab.tabInsets"};

    private static boolean applied;
    /** The user's own value of {@link #NODE_TREES}; null: none. */
    private static String nodeTreesBefore;
    private static final PreferenceChangeListener OPTION = e -> {
        if (KEY.equals(e.getKey())) {
            SwingUtilities.invokeLater(() -> update(isOn()));
        } else if (ToolbarIcons.LARGE_ICONS.equals(e.getKey())) {
            SwingUtilities.invokeLater(ToolbarIcons::install);
        }
    };

    private CompactMode() {
    }

    public static boolean isOn() {
        return Settings.prefs().getBoolean(KEY, false);
    }

    /** At module start, before NetBeans builds its windows. */
    public static void install() {
        removeListener();
        Settings.prefs().addPreferenceChangeListener(OPTION);
        defaults(isOn());
    }

    /** Another look and feel or font: the sizes of that one. */
    public static void again() {
        if (applied) {
            defaults(false);
            defaults(true);
        }
    }

    public static void uninstall() {
        removeListener();
        update(false);
    }

    private static void removeListener() {
        try {
            Settings.prefs().removePreferenceChangeListener(OPTION);
        } catch (IllegalArgumentException ex) {
            // was not listening
        }
    }

    /** The option changed while the windows are shown. On the EDT. */
    private static void update(boolean on) {
        int tree = UIManager.getInt(TREE);
        int table = UIManager.getInt(TABLE);
        if (!defaults(on)) {
            return;
        }
        for (Window w : Window.getWindows()) {
            rows(w, tree, table);
        }
        ToolbarIcons.install();
        ActivityBar.sizeChanged();
    }

    /** The sizes new components get; false: nothing changed. */
    private static boolean defaults(boolean on) {
        if (on == applied) {
            return false;
        }
        applied = on;
        for (String key : HEIGHTS) {
            Object v = UIManager.getLookAndFeelDefaults().get(key);
            UIManager.put(key, on && v instanceof Integer ? (Object) smaller((Integer) v) : null);
        }
        if (on) {
            nodeTreesBefore = System.getProperty(NODE_TREES);
            System.setProperty(NODE_TREES, String.valueOf(UIManager.getInt(TREE)));
        } else if (nodeTreesBefore != null) {
            System.setProperty(NODE_TREES, nodeTreesBefore);
        } else {
            System.clearProperty(NODE_TREES);
        }
        for (String key : INSETS) {
            Object v = UIManager.getLookAndFeelDefaults().get(key);
            UIManager.put(key, on && v instanceof Insets ? smaller((Insets) v) : null);
        }
        return true;
    }

    /** Trees and tables that have the height of the look and feel get the new one. */
    private static void rows(Container in, int tree, int table) {
        for (Component c : in.getComponents()) {
            if (c instanceof JTree && ((JTree) c).getRowHeight() == tree) {
                ((JTree) c).setRowHeight(UIManager.getInt(TREE));
            } else if (c instanceof JTable && ((JTable) c).getRowHeight() == table) {
                ((JTable) c).setRowHeight(UIManager.getInt(TABLE));
            }
            if (c instanceof Container) {
                rows((Container) c, tree, table);
            }
        }
    }

    static int smaller(int height) {
        return (int) Math.round(height * FACTOR);
    }

    static Insets smaller(Insets i) {
        return new Insets(i.top / 2, smaller(i.left), i.bottom / 2, smaller(i.right));
    }
}
