package io.github.chris2011.netbeans.plugins.vscodelook.terminal;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Windows;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JSplitPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import org.netbeans.api.project.Project;
import org.openide.DialogDisplayer;
import org.openide.NotifyDescriptor;
import org.openide.filesystems.FileUtil;
import org.openide.util.RequestProcessor;
import org.openide.windows.TopComponent;

/**
 * The integrated terminal panel, like VS Code's (SPEC.md 2c): terminals in groups (a group shows its terminals side
 * by side), a list of all terminals on the right, buttons for new (+), profile (▾), split and kill; rename with a
 * double click or F2. Every window has its own.
 */
public final class TerminalPanel extends JPanel {

    /** What the panel is shown in: a window of the main window ({@link TerminalWindow}), a tab of a project window. */
    public interface Host {
        boolean isShown();

        /** In front, with its area open. */
        void show();

        void hide();
    }

    private Host host;
    public static final RequestProcessor RP = new RequestProcessor(TerminalPanel.class.getName(), 4);

    public final List<TerminalGroup> groups = new ArrayList<>();
    private TerminalGroup active;
    private TerminalSession focused;
    private final CardLayout cards;
    private final JPanel content;
    private final DefaultListModel<TerminalSession> listModel = new DefaultListModel<>();
    final JList<TerminalSession> list;
    private final JSplitPane body;
    /** True while this code changes the list itself, so its selection events are not user choices. */
    private boolean adjusting;

    private JButton[] toolButtons;

    /** New, profile, split, kill (E2E). */
    public JButton[] toolButtons() {
        return toolButtons;
    }

    public TerminalPanel() {
        setLayout(new BorderLayout());

        TerminalView view = new TerminalView();
        content = view.content;
        cards = (CardLayout) content.getLayout();
        list = view.list;
        list.setModel(listModel);
        body = view.body;
        String[] icons = {"add", "chevron-down", "split", "trash"};
        JButton[] buttons = toolButtons = new JButton[] {view.newButton, view.profileButton, view.splitButton, view.killButton};
        for (int i = 0; i < buttons.length; i++) {
            buttons[i].putClientProperty("JButton.buttonType", "toolBarButton");
            buttons[i].setIcon(io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons.text(icons[i], 18));
            buttons[i].setPreferredSize(new java.awt.Dimension(30, 28));
        }
        view.newButton.addActionListener(e -> newTerminal(TerminalProfiles.preferred(), defaultDir()));
        view.profileButton.addActionListener(e -> profileMenu().show(view.profileButton, 0, view.profileButton.getHeight()));
        view.splitButton.addActionListener(e -> split());
        view.killButton.addActionListener(e -> kill(focused));
        view.tools.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 4));

        list.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> l, Object value, int index, boolean sel, boolean focus) {
                TerminalSession s = (TerminalSession) value;
                TerminalGroup g = groupOf(s);
                String prefix = g == null || g.sessions.size() < 2 ? "" : g.sessions.indexOf(s) == g.sessions.size() - 1 ? "└ " : "├ ";
                JLabel label = (JLabel) super.getListCellRendererComponent(l, prefix + s.title, index, sel, focus);
                label.setIcon(ActivityIcons.text("terminal", 18));
                label.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));
                return label;
            }
        });
        list.addListSelectionListener(e -> {
            if (!adjusting && !e.getValueIsAdjusting() && list.getSelectedValue() != null
                    && list.getSelectedValue() != focused) {
                show(list.getSelectedValue());
            }
        });
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && list.getSelectedValue() != null) {
                    askRename(list.getSelectedValue());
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
                if (!e.isPopupTrigger() || row < 0) {
                    return;
                }
                TerminalSession s = listModel.get(row);
                list.setSelectedIndex(row);
                JPopupMenu menu = new JPopupMenu();
                menu.add(item("Rename…", () -> askRename(s)));
                menu.add(item("Split Terminal", TerminalPanel.this::split));
                menu.add(item("Kill Terminal", () -> kill(s)));
                menu.show(list, e.getX(), e.getY());
            }
        });
        list.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_F2, 0), "rename");
        list.getActionMap().put("rename", new javax.swing.AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                if (list.getSelectedValue() != null) {
                    askRename(list.getSelectedValue());
                }
            }
        });
        view.listScroll.setBorder(BorderFactory.createMatteBorder(0, 1, 0, 0,
                Colors.color("Component.borderColor", "#2B2B2B", "#E4E5E6")));
        body.setResizeWeight(1);
        body.setBorder(BorderFactory.createEmptyBorder());
        add(view, BorderLayout.CENTER);
        updateList();
    }

    public static JButton button(String text, String tooltip, Runnable r) {
        JButton b = new JButton(text);
        b.setToolTipText(tooltip);
        b.putClientProperty("JButton.buttonType", "toolBarButton");
        b.setFocusable(false);
        if (r != null) {
            b.addActionListener(e -> r.run());
        }
        return b;
    }

    public static JMenuItem item(String text, Runnable r) {
        JMenuItem i = new JMenuItem(text);
        i.addActionListener(e -> r.run());
        return i;
    }

    // ---- static entry points ----------------------------------------------------------------------

    /** The terminals of the window the user is in. Call on the EDT. */
    public static TerminalPanel get() {
        io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityHost window = ProjectScope.active().host();
        if (window != null) {
            return window.terminal();
        }
        TopComponent tc = Windows.finder.apply(TerminalWindow.ID);
        return tc instanceof TerminalWindow ? ((TerminalWindow) tc).panel : null;
    }

    public void setHost(Host host) {
        this.host = host;
    }

    public boolean isOpened() {
        return host != null && host.isShown();
    }

    public void open() {
        if (host != null) {
            host.show();
        }
        if (focused != null) {
            focused.component.requestFocusInWindow();
        }
    }

    public void close() {
        if (host != null) {
            host.hide();
        }
    }

    /** Opens a new terminal with the default profile in {@code dir} (Open in Integrated Terminal). */
    public static void openIn(File dir) {
        SwingUtilities.invokeLater(() -> {
            TerminalPanel p = get();
            if (p != null) {
                p.newTerminal(TerminalProfiles.preferred(), dir);
            }
        });
    }

    /** Ctrl+`: show the panel (with a terminal) or hide it. */
    public static void toggle() {
        TerminalPanel p = get();
        if (p == null) {
            return;
        }
        if (p.isOpened() && p.isShowing()) {
            p.close();
        } else {
            p.open();
            if (p.groups.isEmpty()) {
                p.newTerminal(TerminalProfiles.preferred(), defaultDir());
            }
        }
    }

    /** The project of the window the user is in (main project first), else the user's home. */
    public static File defaultDir() {
        Project p = ProjectScope.active().mainProject();
        File dir = p == null ? null : FileUtil.toFile(p.getProjectDirectory());
        return dir != null ? dir : new File(System.getProperty("user.home"));
    }

    // ---- terminals ---------------------------------------------------------------------------------

    public List<TerminalSession> sessions() {
        List<TerminalSession> all = new ArrayList<>();
        groups.forEach(g -> all.addAll(g.sessions));
        return all;
    }

    public TerminalSession focused() {
        return focused;
    }

    /** A new terminal in a new group. */
    public void newTerminal(TerminalProfiles.Profile profile, File dir) {
        start(profile, dir, null);
    }

    /** A new terminal next to the focused one (same profile and folder). */
    public void split() {
        if (focused == null) {
            newTerminal(TerminalProfiles.preferred(), defaultDir());
        } else {
            start(focused.profile, focused.cwd, groupOf(focused));
        }
    }

    private void start(TerminalProfiles.Profile profile, File dir, TerminalGroup into) {
        TerminalProfiles.Profile p = profile;
        if (p.asksForHost()) {
            String host = JOptionPane.showInputDialog(this, "SSH host (user@host):", "Remote Shell", JOptionPane.QUESTION_MESSAGE);
            if (host == null || host.isBlank()) {
                return;
            }
            TerminalProfiles.rememberSshHost(host);
            p = TerminalProfiles.ssh(host.trim());
        }
        TerminalProfiles.Profile chosen = p;
        open();
        RP.post(() -> {
            try {
                TerminalSession s = TerminalSession.factory.start(chosen, dir);
                SwingUtilities.invokeLater(() -> add(s, into));
            } catch (Exception | LinkageError ex) {
                DialogDisplayer.getDefault().notifyLater(new NotifyDescriptor.Message(
                        "Cannot start " + chosen.name + ": " + ex.getMessage(), NotifyDescriptor.ERROR_MESSAGE));
            }
        });
    }

    private void add(TerminalSession s, TerminalGroup into) {
        TerminalGroup g = into != null && groups.contains(into) ? into : new TerminalGroup();
        if (!groups.contains(g)) {
            groups.add(g);
        }
        g.sessions.add(s);
        s.component.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusGained(java.awt.event.FocusEvent e) {
                focused = s;
                adjusting = true;
                try {
                    list.setSelectedValue(s, true);
                } finally {
                    adjusting = false;
                }
            }
        });
        show(s);
    }

    public void rename(TerminalSession s, String title) {
        if (s != null && title != null && !title.isBlank()) {
            s.title = title.trim();
            list.repaint();
        }
    }

    public void askRename(TerminalSession s) {
        String t = (String) JOptionPane.showInputDialog(this, "Terminal name:", "Rename Terminal",
                JOptionPane.PLAIN_MESSAGE, null, null, s.title);
        rename(s, t);
    }

    public void kill(TerminalSession s) {
        if (s == null) {
            return;
        }
        TerminalGroup g = groupOf(s);
        s.close();
        if (g != null) {
            g.sessions.remove(s);
            if (g.sessions.isEmpty()) {
                groups.remove(g);
            }
        }
        List<TerminalSession> left = sessions();
        if (left.isEmpty()) {
            focused = null;
            active = null;
            rebuild();
            close();
        } else {
            show(left.get(left.size() - 1));
        }
    }

    private TerminalGroup groupOf(TerminalSession s) {
        for (TerminalGroup g : groups) {
            if (g.sessions.contains(s)) {
                return g;
            }
        }
        return null;
    }

    /** Makes the session's group visible and focuses the session. */
    private void show(TerminalSession s) {
        focused = s;
        active = groupOf(s);
        rebuild();
        adjusting = true;
        try {
            list.setSelectedValue(s, true);
        } finally {
            adjusting = false;
        }
        s.component.requestFocusInWindow();
    }

    private void rebuild() {
        content.removeAll();
        if (active != null) {
            content.add(groupView(active.sessions, 0), "active");
            cards.show(content, "active");
        }
        updateList();
        content.revalidate();
        content.repaint();
    }

    /** Terminals of a group side by side, as nested split panes with equal widths. */
    public static JComponent groupView(List<TerminalSession> sessions, int from) {
        if (from == sessions.size() - 1) {
            return sessions.get(from).component;
        }
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, sessions.get(from).component,
                groupView(sessions, from + 1));
        split.setResizeWeight(1.0 / (sessions.size() - from));
        split.setBorder(BorderFactory.createEmptyBorder());
        split.setContinuousLayout(true);
        return split;
    }

    private void updateList() {
        adjusting = true;
        try {
            listModel.clear();
            sessions().forEach(listModel::addElement);
        } finally {
            adjusting = false;
        }
        boolean showList = listModel.size() > 1; // VS Code shows the list only with several terminals
        body.getRightComponent().setVisible(showList);
        body.setDividerSize(showList ? 4 : 0);
        if (showList) {
            body.setDividerLocation(Math.max(200, getWidth() - 220));
        }
    }

    private JPopupMenu profileMenu() {
        JPopupMenu menu = new JPopupMenu();
        for (TerminalProfiles.Profile p : TerminalProfiles.all()) {
            menu.add(item(p.name, () -> newTerminal(p, defaultDir())));
        }
        menu.addSeparator();
        javax.swing.JMenu def = new javax.swing.JMenu("Select Default Profile");
        for (TerminalProfiles.Profile p : TerminalProfiles.all()) {
            if (!p.asksForHost()) {
                def.add(item(p.name, () -> Settings.prefs().put(TerminalProfiles.PREF_DEFAULT, p.name)));
            }
        }
        menu.add(def);
        return menu;
    }

    /** Hiding the panel keeps the terminals running (as in VS Code); this ends them all (IDE exit, uninstall). */
    public void killAll() {
        for (TerminalSession s : sessions()) {
            s.close();
        }
        groups.clear();
        focused = null;
        active = null;
        rebuild();
    }
}
