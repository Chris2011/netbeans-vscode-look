package io.github.chris2011.netbeans.plugins.vscodelook.plugins;

import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.HeaderActions;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.SectionLayout;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.ThemeInstaller;

import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import org.netbeans.api.autoupdate.OperationContainer;
import org.netbeans.api.autoupdate.OperationSupport;
import org.netbeans.api.autoupdate.UpdateUnit;
import org.openide.DialogDisplayer;
import org.openide.NotifyDescriptor;
import org.openide.filesystems.FileUtil;
import org.openide.util.RequestProcessor;
import org.openide.windows.WindowManager;

/** The Plugins view of the side bar, like VS Code's Extensions view (SPEC.md 2.5b). */
public final class PluginsView extends JPanel {

    private static final RequestProcessor RP = new RequestProcessor(PluginsView.class.getName(), 1);
    static final String SORT = "plugins.sort";
    static final String NOT_DELETABLE = "Comes with NetBeans or is in a folder without write access: cannot be deleted";
    static final String NEEDED = "NetBeans needs this plugin";
    private static volatile int updateCount;

    private final Timer debounce = new Timer(200, e -> render());
    private volatile List<PluginModel.Entry> entries = List.of();
    /** Plugins change only through this view or NetBeans' plugin manager: not read again with every look at the view. */
    private static final long FRESH = 60_000_000_000L;
    private long loaded = -FRESH;
    /** The page opened last. */
    public PluginPage page;
    /** The groups shown last, for tests. */
    public volatile PluginModel.Groups shown = new PluginModel.Groups();

    /** Number of available updates, for the activity bar badge. */
    public static int updateCount() {
        return updateCount;
    }

    /** Contents of the sections "Updates", "Installed", "Available" (movable like every side bar section). */
    public final JPanel updatesPanel = new JPanel(new BorderLayout());
    public final JPanel installedPanel = new JPanel(new BorderLayout());
    public final JPanel availablePanel = new JPanel(new BorderLayout());
    private static final java.util.Map<ProjectScope, PluginsView> INSTANCES = new java.util.HashMap<>();
    private final ProjectScope scope;

    /** The Plugins view of the main window's side bar: its header (search) is the view, its lists are sections. */
    public static PluginsView instance() {
        return of(ProjectScope.MAIN);
    }

    /** The Plugins view of one window (the same plugins everywhere, but its own components). Call on the EDT. */
    public static PluginsView of(ProjectScope scope) {
        PluginsView v = INSTANCES.get(scope);
        if (v == null) {
            v = new PluginsView(scope);
            INSTANCES.put(scope, v);
        }
        return v;
    }

    /** A project window closed. */
    public static void dispose(ProjectScope scope) {
        INSTANCES.remove(scope);
    }

    public PluginsView() {
        this(ProjectScope.MAIN);
    }

    private PluginsView(ProjectScope scope) {
        this.scope = scope;
        initComponents();
        debounce.setRepeats(false);
        search.putClientProperty("JTextField.placeholderText", "Search Plugins");
        search.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                debounce.restart();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                debounce.restart();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                debounce.restart();
            }
        });

        for (JButton b : new JButton[] {refreshButton, moreButton}) {
            b.putClientProperty("JButton.buttonType", "toolBarButton");
        }
        refreshButton.addActionListener(e -> reload(true));
        moreButton.addActionListener(e -> {
            JPopupMenu menu = new JPopupMenu();
            menu.add(sortBy());
            menu.addSeparator();
            menu.add(item("Install from File (.nbm)…", this::installFromFile));
            menu.add(item("Open Plugins Dialog", PluginsView::openPluginsDialog));
            menu.show(moreButton, 0, moreButton.getHeight());
        });
        top.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        ((java.awt.BorderLayout) top.getLayout()).setVgap(4);

        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing()
                    && System.nanoTime() - loaded > FRESH) {
                reload(false);
            }
        });
        reload(false);
    }

    private static JMenuItem item(String text, Runnable r) {
        JMenuItem item = new JMenuItem(text);
        item.addActionListener(e -> r.run());
        return item;
    }

    /** "Sort By", for the three lists of every window. */
    static javax.swing.JMenu sortBy() {
        return HeaderActions.sortBy(sort(), new String[] {"name", "downloads", "added", "enabled", "disabled"},
                new String[] {"Name", "Downloads", "Recently Added", "Enabled First", "Disabled First"}, v -> {
                    Settings.prefs().put(SORT, v);
                    INSTANCES.values().forEach(PluginsView::render);
                });
    }

    static String sort() {
        return Settings.prefs().get(SORT, "name");
    }

    /** Reads the plugins in the background; with {@code catalogs} the update centers are asked first (network). */
    public void reload(boolean catalogs) {
        loaded = System.nanoTime();
        status.setText(catalogs ? "Checking for updates…" : "Loading…");
        RP.post(() -> {
            String problem = null;
            if (catalogs) {
                try {
                    Plugins.refreshCatalogs();
                } catch (Exception ex) {
                    problem = "Update centers not reachable: " + ex.getMessage();
                }
            }
            List<PluginModel.Entry> all = Plugins.entries();
            String note = problem;
            SwingUtilities.invokeLater(() -> {
                entries = all;
                render();
                if (page != null) {
                    all.stream().filter(p -> p.codeName.equals(page.shown.codeName)).findFirst().ifPresent(page::show);
                }
                if (note != null) {
                    status.setText(note);
                }
                if (isShowing()) {
                    RP.post(() -> PluginPortal.refresh(Plugins.portalCatalog(), () -> SwingUtilities.invokeLater(() -> reload(false))));
                }
            });
        });
    }

    /** Rebuilds the sections for the current search text. */
    public void render() {
        PluginModel.Groups g = PluginModel.group(entries, search.getText(), sort());
        shown = g;
        updateCount = PluginModel.group(entries, "").updates.size();
        ActivityBar.refresh();
        fill(updatesPanel, g.updates, "No updates");
        if (!g.updates.isEmpty()) {
            updatesPanel.add(updateAllButton(), BorderLayout.NORTH);
        }
        fill(installedPanel, g.installed, "No installed plugins match");
        fill(availablePanel, g.available, "No available plugins match");
        SectionLayout.retitle(scope, "plugins.updates", "Updates  " + g.updates.size());
        SectionLayout.retitle(scope, "plugins.installed", "Installed  " + g.installed.size());
        SectionLayout.retitle(scope, "plugins.available", "Available  " + g.available.size());
        status.setText(g.installed.size() + " installed, " + g.available.size() + " available"
                + (g.updates.isEmpty() ? "" : ", " + g.updates.size() + " update" + (g.updates.size() == 1 ? "" : "s")));
    }

    private JPanel updateAllButton() {
        JButton all = new JButton("Update All (" + updateCount + ")");
        all.putClientProperty("FlatLaf.style", io.github.chris2011.netbeans.plugins.vscodelook.common.Colors.ACCENT_BUTTON);
        all.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        all.setFocusable(false);
        all.addActionListener(e -> updateAll());
        JPanel row = new JPanel(new BorderLayout());
        row.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        row.add(all);
        return row;
    }

    /** Updates every plugin with an update in one wizard, also those the search text hides. */
    public void updateAll() {
        List<UpdateUnit> units = new java.util.ArrayList<>();
        PluginModel.group(entries, "").updates.forEach(e -> units.add((UpdateUnit) e.unit));
        Plugins.installOrUpdate(units);
        reload(false);
    }

    private void fill(JPanel panel, List<PluginModel.Entry> rows, String empty) {
        panel.removeAll();
        if (rows.isEmpty()) {
            JLabel none = new JLabel(empty);
            none.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
            none.setEnabled(false);
            panel.add(none, BorderLayout.NORTH);
        } else {
            panel.add(list(rows));
        }
        panel.revalidate();
        panel.repaint();
    }


    private JScrollPane list(List<PluginModel.Entry> rows) {
        DefaultListModel<PluginModel.Entry> model = new DefaultListModel<>();
        rows.forEach(model::addElement);
        JList<PluginModel.Entry> list = new JList<>(model);
        list.setCellRenderer(new PluginCell());
        list.setPrototypeCellValue(new PluginModel.Entry("", "Name", "Text", "", "1.0", "2.0", true, null)); // all rows alike
        list.addMouseMotionListener(new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                JLabel action = PluginCell.actionAt(list, e.getPoint());
                list.setCursor(Cursor.getPredefinedCursor(action == null || !action.isEnabled()
                        ? Cursor.DEFAULT_CURSOR : Cursor.HAND_CURSOR));
                list.setToolTipText(action == null || !action.getText().isEmpty() ? null : action.isEnabled() ? action.getName()
                        : "Delete".equals(action.getName())
                        ? NOT_DELETABLE : NEEDED);
            }
        });
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int row = list.locationToIndex(e.getPoint());
                if (row < 0 || !SwingUtilities.isLeftMouseButton(e) || !list.getCellBounds(row, row).contains(e.getPoint())) {
                    return;
                }
                JLabel action = PluginCell.actionAt(list, e.getPoint());
                if (action == null && e.getClickCount() == 1) {
                    openPage(model.get(row));
                } else if (action != null && action.isEnabled() && e.getClickCount() == 1) {
                    act(action.getName(), model.get(row));
                }
            }

            @Override
            public void mousePressed(MouseEvent e) {
                popup(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                popup(e);
            }

            private void popup(MouseEvent e) {
                int row = list.locationToIndex(e.getPoint());
                if (e.isPopupTrigger() && row >= 0) {
                    menu(model.get(row)).show(list, e.getX(), e.getY());
                }
            }
        });
        list.getInputMap().put(javax.swing.KeyStroke.getKeyStroke("ENTER"), "page");
        list.getActionMap().put("page", new javax.swing.AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                if (list.getSelectedValue() != null) {
                    openPage(list.getSelectedValue());
                }
            }
        });
        JScrollPane scroll = new JScrollPane(list);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        return scroll;
    }

    private JPopupMenu menu(PluginModel.Entry e) {
        JPopupMenu menu = new JPopupMenu();
        for (String action : List.of(e.primaryAction(), e.switchAction(), e.deleteAction())) {
            if (!action.isEmpty()) {
                JMenuItem item = item("Update".equals(action) ? "Update to " + e.availableVersion : action, () -> act(action, e));
                item.setEnabled("Delete".equals(action) ? e.canDelete : !action.equals(e.switchAction()) || e.canSwitch);
                menu.add(item);
            }
        }
        return menu;
    }

    /** The page of a plugin in the editor area of this view's window; one for all plugins. */
    public void openPage(PluginModel.Entry e) {
        if (page == null || !page.isOpened()) {
            page = new PluginPage(this);
            org.openide.windows.Mode editors = scope.editors();
            if (editors != null) {
                editors.dockInto(page);
            }
        }
        page.show(e);
        page.open();
        page.requestVisible(); // the focus stays in the list
    }

    void act(String action, PluginModel.Entry e) {
        switch (action) {
            case "Install", "Update" -> {
                Plugins.installOrUpdate(List.of((UpdateUnit) e.unit));
                reload(false);
            }
            case "Restart" -> ThemeInstaller.restart();
            case "Enable", "Disable", "Delete" -> direct(Plugins.Direct.valueOf(action.toUpperCase(java.util.Locale.ROOT)), e);
            default -> { }
        }
    }

    private void direct(Plugins.Direct op, PluginModel.Entry e) {
        String verb = op.name().toLowerCase(java.util.Locale.ROOT);
        RP.post(() -> {
            try {
                OperationContainer<OperationSupport> changes = Plugins.prepare(op, (UpdateUnit) e.unit);
                List<String> others = changes.listAll().stream().filter(i -> i.getUpdateUnit() != e.unit)
                        .map(i -> i.getUpdateElement().getDisplayName()).sorted().toList();
                String text = "Do you want to " + verb + " " + e.name + "?";
                if (!others.isEmpty()) {
                    text += "\n\nThis also " + verb + "s:\n" + String.join("\n", others.subList(0, Math.min(10, others.size())))
                            + (others.size() > 10 ? "\nand " + (others.size() - 10) + " more" : "");
                }
                if (DialogDisplayer.getDefault().notify(new NotifyDescriptor.Confirmation(text, "Plugins",
                        NotifyDescriptor.OK_CANCEL_OPTION)) != NotifyDescriptor.OK_OPTION) {
                    return;
                }
                Plugins.run(op, e.name, changes);
            } catch (Exception ex) {
                DialogDisplayer.getDefault().notifyLater(new NotifyDescriptor.Message(
                        "Could not " + verb + " " + e.name + ": " + ex.getMessage(), NotifyDescriptor.ERROR_MESSAGE));
            }
            SwingUtilities.invokeLater(() -> reload(false));
        });
    }

    void installFromFile() {
        JFileChooser chooser = new JFileChooser();
        chooser.setMultiSelectionEnabled(true);
        chooser.setFileFilter(new FileNameExtensionFilter("NetBeans Plugins (*.nbm)", "nbm"));
        if (chooser.showOpenDialog(WindowManager.getDefault().getMainWindow()) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File[] files = chooser.getSelectedFiles();
        for (int i = 0; i < files.length; i++) {
            files[i] = FileUtil.normalizeFile(files[i]);
        }
        Plugins.installOrUpdate(Plugins.unitsFromFiles(files));
        reload(false);
    }

    static void openPluginsDialog() {
        javax.swing.Action a = FileUtil.getConfigObject(
                "Actions/System/org-netbeans-modules-autoupdate-ui-actions-PluginManagerAction.instance", javax.swing.Action.class);
        if (a != null) {
            PluginsRedirect.allowClassic();
            a.actionPerformed(new java.awt.event.ActionEvent(PluginsView.class, java.awt.event.ActionEvent.ACTION_PERFORMED, ""));
        }
    }

    /** This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {
        top = new javax.swing.JPanel();
        tools = new javax.swing.JPanel();
        search = new javax.swing.JTextField();
        refreshButton = new javax.swing.JButton();
        moreButton = new javax.swing.JButton();
        status = new javax.swing.JLabel();

        setLayout(new java.awt.BorderLayout());

        top.setLayout(new java.awt.BorderLayout());
        tools.setLayout(new javax.swing.BoxLayout(tools, 2));
        tools.add(search);

        refreshButton.setText("⟳");
        refreshButton.setToolTipText("Check for Updates (reload catalogs)");
        refreshButton.setFocusable(false);
        tools.add(refreshButton);

        moreButton.setText("…");
        moreButton.setToolTipText("More Actions");
        moreButton.setFocusable(false);
        tools.add(moreButton);

        top.add(tools, java.awt.BorderLayout.NORTH);

        status.setText(" ");
        top.add(status, java.awt.BorderLayout.SOUTH);

        add(top, java.awt.BorderLayout.NORTH);
    }// </editor-fold>//GEN-END:initComponents

    // Variables declaration - do not modify//GEN-BEGIN:variables
    javax.swing.JPanel top;
    javax.swing.JPanel tools;
    public javax.swing.JTextField search;
    javax.swing.JButton refreshButton;
    javax.swing.JButton moreButton;
    public javax.swing.JLabel status;
    // End of variables declaration//GEN-END:variables
}
