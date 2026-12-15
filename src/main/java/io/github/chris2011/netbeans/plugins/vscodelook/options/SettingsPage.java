package io.github.chris2011.netbeans.plugins.vscodelook.options;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.providers.ViewProvider;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.SettingDef;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.SettingsRegistry;
import java.awt.Component;
import java.awt.Font;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;

/**
 * The settings page (SPEC.md 2e.3), like VS Code's settings editor: categories as a tree on the left, all settings on
 * the right in category order. The search filters across all categories (title, description, key). A changed
 * setting has a colored edge and a reset button. Changes are kept until Apply/OK; {@link #changes} tells the dialog.
 */
public final class SettingsPage {

    final SettingsPanel view = new SettingsPanel();
    /** Edited but not yet applied values, by preference key. */
    final Map<String, String> pending = new HashMap<>();
    private final Map<String, SettingRow> rows = new LinkedHashMap<>();
    private final Map<String, JLabel> headers = new LinkedHashMap<>();
    private final List<Runnable> refreshers = new ArrayList<>();
    private final Runnable changed;
    /** Extra controls per category (e.g. "Reset Activity Bar Order"). */
    private final Map<String, JComponent> extras;

    public SettingsPage(Map<String, JComponent> extras, Runnable changed) {
        this.extras = extras;
        this.changed = changed;
        view.searchField.putClientProperty("JTextField.placeholderText", "Search settings");
        view.searchField.putClientProperty("JTextField.showClearButton", true);
        view.openJsonButton.putClientProperty("JButton.buttonType", "toolBarButton");
        view.openJsonButton.addActionListener(e -> ViewProvider.openJson());
        view.top.setBorder(BorderFactory.createEmptyBorder(0, 0, 6, 0));
        view.split.setDividerLocation(170);
        view.split.setBorder(BorderFactory.createEmptyBorder());
        view.settingsScroll.getVerticalScrollBar().setUnitIncrement(16);
        build();
        view.searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                filter(view.searchField.getText());
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                filter(view.searchField.getText());
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                filter(view.searchField.getText());
            }
        });
        view.categoryTree.addTreeSelectionListener(e -> {
            Object node = e.getPath().getLastPathComponent();
            if (node instanceof DefaultMutableTreeNode && ((DefaultMutableTreeNode) node).getUserObject() instanceof Category) {
                JLabel header = headers.get(((Category) ((DefaultMutableTreeNode) node).getUserObject()).id);
                if (header != null && header.isVisible()) {
                    view.settingsList.scrollRectToVisible(header.getBounds());
                }
            }
        });
    }

    /** A tree node: category id and title. */
    static final class Category {
        final String id;
        final String title;

        Category(String id, String title) {
            this.id = id;
            this.title = title;
        }

        @Override
        public String toString() {
            return title;
        }
    }

    private void build() {
        DefaultMutableTreeNode root = new DefaultMutableTreeNode("VS Code Look");
        for (Map.Entry<String, String> c : SettingsRegistry.CATEGORIES.entrySet()) {
            root.add(new DefaultMutableTreeNode(new Category(c.getKey(), c.getValue())));
            JLabel header = new JLabel(c.getValue());
            header.setFont(header.getFont().deriveFont(Font.BOLD, header.getFont().getSize2D() + 3f));
            header.setBorder(BorderFactory.createEmptyBorder(12, 12, 2, 8));
            header.setAlignmentX(Component.LEFT_ALIGNMENT);
            headers.put(c.getKey(), header);
            view.settingsList.add(header);
            for (SettingDef d : SettingsRegistry.inCategory(c.getKey())) {
                SettingRow row = row(d);
                rows.put(d.key, row);
                view.settingsList.add(row);
            }
            JComponent extra = extras.get(c.getKey());
            if (extra != null) {
                extra.setAlignmentX(Component.LEFT_ALIGNMENT);
                view.settingsList.add(extra);
            }
        }
        view.categoryTree.setModel(new DefaultTreeModel(root));
        view.categoryTree.setSelectionPath(new TreePath(new Object[] {root, root.getFirstChild()}));
    }

    private SettingRow row(SettingDef d) {
        SettingRow row = new SettingRow();
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.titleLabel.setText("<html><b>" + d.title + "</b>");
        row.descriptionLabel.setText("<html>" + d.description + " <font color='" + Colors.hex("VSCodeLook.descriptionForeground",
                "#8C8C8C", "#606060") + "'>(" + d.category + "." + d.name + ")</font>");
        row.resetButton.putClientProperty("JButton.buttonType", "toolBarButton");
        JComponent editor;
        Runnable refresh;
        switch (d.type) {
            case BOOLEAN: {
                JCheckBox box = new JCheckBox("Enabled");
                box.addActionListener(e -> edit(d, String.valueOf(box.isSelected())));
                refresh = () -> box.setSelected(Boolean.parseBoolean(value(d)));
                editor = box;
                break;
            }
            case CHOICE: {
                JComboBox<String> combo = new JComboBox<>();
                List<String> values = new ArrayList<>();
                refresh = () -> {
                    Map<String, String> choices = d.choices();
                    if (!choices.containsKey(value(d))) {
                        choices.put(value(d), value(d)); // e.g. a profile that is gone: still show it
                    }
                    values.clear();
                    values.addAll(choices.keySet());
                    combo.setModel(new javax.swing.DefaultComboBoxModel<>(choices.values().toArray(new String[0])));
                    combo.setSelectedIndex(values.indexOf(value(d)));
                };
                combo.addActionListener(e -> {
                    int i = combo.getSelectedIndex();
                    if (i >= 0 && i < values.size() && !values.get(i).equals(value(d))) {
                        edit(d, values.get(i));
                    }
                });
                editor = combo;
                break;
            }
            default: {
                JTextField field = new JTextField(30);
                field.getDocument().addDocumentListener(new DocumentListener() {
                    @Override
                    public void insertUpdate(DocumentEvent e) {
                        typed();
                    }

                    @Override
                    public void removeUpdate(DocumentEvent e) {
                        typed();
                    }

                    @Override
                    public void changedUpdate(DocumentEvent e) {
                        typed();
                    }

                    private void typed() {
                        if (!field.getText().equals(value(d))) {
                            edit(d, field.getText());
                        }
                    }
                });
                refresh = () -> {
                    if (!field.getText().equals(value(d))) {
                        field.setText(value(d));
                    }
                };
                editor = field;
            }
        }
        row.editorHolder.add(editor);
        row.resetButton.addActionListener(e -> {
            edit(d, d.defaultValue);
            refresh.run();
        });
        Runnable all = () -> {
            refresh.run();
            mark(row, d);
        };
        refreshers.add(all);
        all.run();
        return row;
    }

    /** The value shown: edited or stored. */
    String value(SettingDef d) {
        return pending.getOrDefault(d.key, d.value());
    }

    private void edit(SettingDef d, String value) {
        if (value.equals(d.value())) {
            pending.remove(d.key);
        } else {
            pending.put(d.key, value);
        }
        mark(rows.get(d.key), d);
        changed.run();
    }

    /** VS Code: a colored bar at the left edge of a setting that is not at its default; then reset is offered. */
    private void mark(SettingRow row, SettingDef d) {
        if (row == null) {
            return;
        }
        boolean modified = !value(d).equals(d.defaultValue);
        row.setBorder(BorderFactory.createMatteBorder(0, 3, 0, 0, modified
                ? Colors.color("VSCodeLook.settings.modifiedItemIndicator", "#0078D4", "#0069CC")
                : view.settingsList.getBackground()));
        row.resetButton.setVisible(modified);
    }

    /** Shows the settings matching all words of {@code text}; headers of empty categories are hidden. */
    void filter(String text) {
        String[] words = text.toLowerCase(Locale.ROOT).trim().split("\\s+");
        for (String category : SettingsRegistry.CATEGORIES.keySet()) {
            boolean any = false;
            for (SettingDef d : SettingsRegistry.inCategory(category)) {
                boolean match = true;
                for (String w : words) {
                    match &= w.isEmpty() || d.searchText().contains(w);
                }
                rows.get(d.key).setVisible(match);
                any |= match;
            }
            headers.get(category).setVisible(any);
            JComponent extra = extras.get(category);
            if (extra != null) {
                extra.setVisible(any && words.length == 1 && words[0].isEmpty());
            }
        }
        view.settingsList.revalidate();
        view.settingsList.repaint();
    }

    /** Back to the stored values (dialog opened, cancelled, or settings.json changed). */
    void reload() {
        pending.clear();
        refreshers.forEach(Runnable::run);
    }

    void apply() {
        for (SettingDef d : SettingsRegistry.ALL) {
            String v = pending.get(d.key);
            if (v != null) {
                d.set(v);
            }
        }
        pending.clear();
        refreshers.forEach(Runnable::run);
    }

    boolean isChanged() {
        return !pending.isEmpty();
    }

    /** Categories in the tree (E2E). */
    public int categoryCount() {
        return view.categoryTree.getModel().getChildCount(view.categoryTree.getModel().getRoot());
    }

    /** Rows by preference key (tests). */
    Map<String, SettingRow> rows() {
        return rows;
    }

    JButton openJsonButton() {
        return view.openJsonButton;
    }
}
