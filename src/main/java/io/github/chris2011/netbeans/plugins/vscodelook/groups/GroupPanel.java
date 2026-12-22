package io.github.chris2011.netbeans.plugins.vscodelook.groups;

import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.WorkspaceColors;
import java.awt.Component;
import java.awt.Dialog;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JToggleButton;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import org.openide.DialogDescriptor;
import org.openide.DialogDisplayer;
import org.openide.NotifyDescriptor;

/**
 * The dialog "Project Groups" (Matisse form): at the left the groups and "New Group", at the right name, color and the
 * projects that belong to it, the whole workspace with one tick.
 */
public final class GroupPanel extends javax.swing.JPanel {

    /** The first in the list: the group to be made. */
    private static final ProjectGroups.Group NEW = new ProjectGroups.Group("", "#000000", List.of());

    final JButton save = new JButton("Create Group");
    final JButton delete = new JButton("Delete Group");
    private final JButton close = new JButton("Close");
    private final Map<JToggleButton, String> swatches = new LinkedHashMap<>();
    private final Map<JCheckBox, File> boxes = new LinkedHashMap<>();
    /** The projects of the window. */
    private final Collection<File> workspace;
    /** Ticked in a new group. */
    private final Collection<File> chosen;
    /** Told what is wrong with the input; null: nothing. */
    private java.util.function.Consumer<String> problem = p -> { };

    public GroupPanel() { // for the form editor
        this(List.of(), List.of());
    }

    /** {@code chosen}: the projects a new group begins with; none: the whole workspace. */
    GroupPanel(Collection<File> workspace, Collection<File> chosen) {
        this.workspace = workspace;
        this.chosen = chosen.isEmpty() ? workspace : chosen;
        initComponents();
        nameLabel.setLabelFor(name);
        name.setName("group.name");
        save.setName("group.save");
        name.putClientProperty("JTextField.placeholderText", "Name of the group");
        groups.getAccessibleContext().setAccessibleName("Groups");
        projectsScroll.getVerticalScrollBar().setUnitIncrement(16);
        groups.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus) {
                ProjectGroups.Group g = (ProjectGroups.Group) value;
                JLabel l = (JLabel) super.getListCellRendererComponent(list, g == NEW ? "New Group" : g.name, index, selected, focus);
                l.setIcon(new GroupIcon(g == NEW ? null : g.color));
                return l;
            }
        });
        ButtonGroup one = new ButtonGroup();
        WorkspaceColors.THEMES.forEach((text, color) -> {
            JToggleButton b = new JToggleButton(new GroupIcon(color));
            b.putClientProperty("JButton.buttonType", "toolBarButton");
            b.setToolTipText(text);
            b.getAccessibleContext().setAccessibleName(text);
            one.add(b);
            colors.add(b);
            swatches.put(b, color);
        });
        name.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                check();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                check();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                check();
            }
        });
        whole.addActionListener(e -> {
            boxes.forEach((box, dir) -> box.setSelected(whole.isSelected() && workspace.contains(dir)));
            check();
        });
        groups.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && groups.getSelectedValue() != null) {
                load(groups.getSelectedValue());
            }
        });
        fill(null);
    }

    /** The groups there are; selects the one with that name, else the new one. */
    final void fill(String select) {
        DefaultListModel<ProjectGroups.Group> model = new DefaultListModel<>();
        model.addElement(NEW);
        ProjectGroups.all().forEach(model::addElement);
        groups.setModel(model);
        int at = 0;
        for (int i = 1; i < model.size(); i++) {
            at = model.get(i).name.equals(select) ? i : at;
        }
        groups.setSelectedIndex(at);
        groups.ensureIndexIsVisible(at);
    }

    private void load(ProjectGroups.Group g) {
        String color = g == NEW ? ProjectGroups.freeColor() : g.color;
        swatches.forEach((b, c) -> b.setSelected(c.equalsIgnoreCase(color)));
        Collection<File> ticked = g == NEW ? chosen : g.dirs;
        Set<File> all = new LinkedHashSet<>(workspace);
        all.addAll(ticked);
        List<File> sorted = new ArrayList<>(all);
        sorted.sort(Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        projects.removeAll();
        boxes.clear();
        for (File dir : sorted) {
            JCheckBox box = new JCheckBox(workspace.contains(dir) ? dir.getName() : dir.getName() + " (not in this window)", ticked.contains(dir));
            box.setToolTipText(dir.getPath());
            box.addActionListener(e -> check());
            boxes.put(box, dir);
            projects.add(box);
        }
        projects.revalidate();
        projects.repaint();
        save.setText(g == NEW ? "Create Group" : "Save");
        delete.setVisible(g != NEW);
        name.setText(g.name);
        check();
    }

    private Set<File> ticked() {
        return boxes.entrySet().stream().filter(e -> e.getKey().isSelected()).map(Map.Entry::getValue)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** What the user has entered. */
    ProjectGroups.Group entered() {
        String color = swatches.entrySet().stream().filter(e -> e.getKey().isSelected()).map(Map.Entry::getValue).findFirst()
                .orElse(groups.getSelectedValue().color); // one made elsewhere
        return new ProjectGroups.Group(name.getText(), color, ticked());
    }

    private String old() {
        ProjectGroups.Group g = groups.getSelectedValue();
        return g == null || g == NEW ? null : g.name;
    }

    private void check() {
        if (groups.getSelectedValue() == null) {
            return;
        }
        Set<File> ticked = ticked();
        whole.setText("Whole workspace (" + workspace.size() + (workspace.size() == 1 ? " project)" : " projects)"));
        whole.setSelected(!workspace.isEmpty() && ticked.containsAll(workspace));
        whole.setEnabled(!workspace.isEmpty());
        ProjectGroups.Group g = entered();
        boolean taken = !g.name.equals(old()) && ProjectGroups.get(g.name) != null;
        problem.accept(taken ? "There is a group with this name." : null);
        save.setEnabled(!g.name.isEmpty() && !taken && !ticked.isEmpty());
    }

    void save() {
        ProjectGroups.save(old(), entered());
    }

    /** Asks first; true: deleted. */
    static boolean delete(String group) {
        NotifyDescriptor d = new NotifyDescriptor.Confirmation("Delete the group \"" + group + "\"? Its projects stay open. Those in no other group belong to the workspace again.",
                "Delete Group", NotifyDescriptor.YES_NO_OPTION);
        if (DialogDisplayer.getDefault().notify(d) != NotifyDescriptor.YES_OPTION) {
            return false;
        }
        ProjectGroups.delete(group);
        return true;
    }

    /** Opens the dialog: with that group, or (null) a new one of {@code chosen} (none: the whole workspace). Call on the EDT. */
    public static void show(ProjectScope scope, String group, Collection<File> chosen) {
        ProjectGroups.importOnce();
        List<File> workspace = Arrays.stream(scope.projects()).map(GroupNodes::dir).filter(d -> d != null).collect(Collectors.toList());
        GroupPanel panel = new GroupPanel(workspace, chosen);
        panel.fill(group);
        panel.setBorder(javax.swing.BorderFactory.createEmptyBorder(12, 12, 0, 12));
        DialogDescriptor d = new DialogDescriptor(panel, "Project Groups", true, new Object[] {panel.save, panel.close}, panel.save,
                DialogDescriptor.DEFAULT_ALIGN, null, null);
        d.setAdditionalOptions(new Object[] {panel.delete});
        d.setClosingOptions(new Object[] {panel.save, panel.close});
        org.openide.NotificationLineSupport line = d.createNotificationLineSupport();
        panel.problem = p -> {
            if (p == null) {
                line.clearMessages();
            } else {
                line.setErrorMessage(p);
            }
        };
        panel.save.addActionListener(e -> panel.save());
        panel.delete.addActionListener(e -> {
            if (delete(panel.old())) {
                panel.fill(null);
            }
        });
        Dialog dialog = DialogDisplayer.getDefault().createDialog(d);
        dialog.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowOpened(java.awt.event.WindowEvent e) {
                panel.name.requestFocusInWindow();
            }
        });
        dialog.setVisible(true);
        dialog.dispose();
    }

    /** This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {
        java.awt.GridBagConstraints gridBagConstraints;

        groupsScroll = new javax.swing.JScrollPane();
        groups = new javax.swing.JList<>();
        nameLabel = new javax.swing.JLabel();
        name = new javax.swing.JTextField();
        colors = new javax.swing.JPanel();
        whole = new javax.swing.JCheckBox();
        projectsScroll = new javax.swing.JScrollPane();
        projects = new javax.swing.JPanel();

        setLayout(new java.awt.GridBagLayout());

        groupsScroll.setPreferredSize(new java.awt.Dimension(180, 320));

        groups.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        groupsScroll.setViewportView(groups);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.gridheight = 6;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weighty = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 0, 16);
        add(groupsScroll, gridBagConstraints);

        nameLabel.setText("Name");
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.anchor = 17;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 4, 0);
        add(nameLabel, gridBagConstraints);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = 17;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 12, 0);
        add(name, gridBagConstraints);

        colors.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 0, 0));
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = 17;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 12, 0);
        add(colors, gridBagConstraints);

        whole.setText("Whole workspace");
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.anchor = 17;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 4, 0);
        add(whole, gridBagConstraints);

        projectsScroll.setPreferredSize(new java.awt.Dimension(380, 260));

        projects.setLayout(new javax.swing.BoxLayout(projects, javax.swing.BoxLayout.Y_AXIS));
        projectsScroll.setViewportView(projects);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 4;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 1.0;
        add(projectsScroll, gridBagConstraints);
    }// </editor-fold>//GEN-END:initComponents

    // Variables declaration - do not modify//GEN-BEGIN:variables
    javax.swing.JScrollPane groupsScroll;
    javax.swing.JList<ProjectGroups.Group> groups;
    javax.swing.JLabel nameLabel;
    javax.swing.JTextField name;
    javax.swing.JPanel colors;
    javax.swing.JCheckBox whole;
    javax.swing.JScrollPane projectsScroll;
    javax.swing.JPanel projects;
    // End of variables declaration//GEN-END:variables
}
