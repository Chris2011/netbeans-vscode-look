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
import javax.swing.plaf.basic.BasicSplitPaneUI;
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

        /** In front, with its area open; {@code activate}: the keyboard goes there, too. */
        void show(boolean activate);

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
    private static final String LIST_WIDTH = "terminal.listWidth";

    final JList<TerminalSession> list;
    private final JSplitPane body;
    /** True while this code changes the list itself, so its selection events are not user choices. */
    private boolean adjusting;

    /** The only terminal's name. */
    private final JLabel name = new JLabel();
    /** The shell in a terminal may change: another one started in it, or left again. */
    private final javax.swing.Timer shells = new javax.swing.Timer(1500, e -> updateShells());
    private final java.util.concurrent.atomic.AtomicBoolean looking = new java.util.concurrent.atomic.AtomicBoolean();

    private void updateShells() {
        List<TerminalSession> all = sessions();
        if (all.isEmpty() || !looking.compareAndSet(false, true)) {
            return;
        }
        RP.post(() -> {
            boolean changed = false;
            try {
                for (TerminalSession s : all) {
                    changed |= s.updateShell();
                }
            } finally {
                looking.set(false);
            }
            if (changed) {
                SwingUtilities.invokeLater(this::namesChanged);
            }
        });
    }

    private void namesChanged() {
        list.repaint();
        TerminalSession only = listModel.size() == 1 ? listModel.get(0) : null;
        name.setVisible(only != null);
        name.setText(only == null ? "" : only.label());
    }

    /** E2E. */
    public int listWidth() {
        return list.getWidth();
    }

    /** Names shown (tests, E2E). */
    public List<String> labels() {
        List<String> out = new ArrayList<>();
        sessions().forEach(s -> out.add(s.label()));
        return out;
    }

    private JPopupMenu menu(TerminalSession s) {
        JPopupMenu menu = new JPopupMenu();
        menu.add(item("Rename…", () -> askRename(s)));
        javax.swing.JMenu shell = new javax.swing.JMenu("Switch Shell");
        for (TerminalProfiles.Profile p : TerminalProfiles.all()) {
            shell.add(item(p.name, () -> switchShell(s, p)));
        }
        shell.setToolTipText("Ends what runs in this terminal and starts the shell in the same folder");
        menu.add(shell);
        menu.add(item("Split Terminal", this::split));
        menu.add(item("Kill Terminal", () -> kill(s)));
        return menu;
    }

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
                JLabel label = (JLabel) super.getListCellRendererComponent(l, prefix + s.label(), index, sel, focus);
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
                list.setSelectedIndex(row);
                menu(listModel.get(row)).show(list, e.getX(), e.getY());
            }
        });
        // the only terminal has no list: its name is before the buttons, as in VS Code
        name.setIcon(ActivityIcons.text("terminal", 18));
        // the terminal's card instead of a tooltip, as in VS Code: over the name and over each row of the list
        TerminalCard.attach(name, (c, p) -> focused == null ? null : new Object[] {focused, new java.awt.Rectangle(0, 0,
                c.getWidth(), c.getHeight())});
        TerminalCard.attach(list, (c, p) -> {
            int row = list.locationToIndex(p);
            java.awt.Rectangle cell = row < 0 ? null : list.getCellBounds(row, row);
            return cell == null || !cell.contains(p) ? null : new Object[] {listModel.get(row), cell};
        });
        name.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 8));
        name.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) {
                    askRename(focused);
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
                if (e.isPopupTrigger() && focused != null) {
                    menu(focused).show(name, e.getX(), e.getY());
                }
            }
        });
        view.tools.add(name, 0);
        shells.setRepeats(true);
        addHierarchyListener(e -> { // only while it is seen
            if ((e.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED) != 0) {
                if (isShowing()) {
                    shells.start();
                } else {
                    shells.stop();
                }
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
        addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentResized(java.awt.event.ComponentEvent e) {
                placeList();
            }
        });
        watchDivider();
        body.addPropertyChangeListener("UI", e -> watchDivider());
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
            host.show(true);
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

    /** Opens a new terminal with the default profile in {@code dir} (Open in Terminal). */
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
            if (p.groups.isEmpty() && !p.restoring) {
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

    /** Another shell in the place of {@code s}, in the same folder and with its name. */
    void switchShell(TerminalSession s, TerminalProfiles.Profile profile) {
        start(profile, s.cwd, groupOf(s), s);
    }

    /** The project {@code dir} belongs to (its folder or one above), else the folder's name. Call on the EDT. */
    private static String nameOf(File dir) {
        String best = null;
        int depth = -1;
        for (Project p : org.netbeans.api.project.ui.OpenProjects.getDefault().getOpenProjects()) {
            File f = FileUtil.toFile(p.getProjectDirectory());
            if (f != null && dir != null && dir.toPath().startsWith(f.toPath()) && f.getPath().length() > depth) {
                depth = f.getPath().length();
                best = org.netbeans.api.project.ProjectUtils.getInformation(p).getDisplayName();
            }
        }
        return best;
    }

    private void start(TerminalProfiles.Profile profile, File dir, TerminalGroup into) {
        start(profile, dir, into, null);
    }

    private void start(TerminalProfiles.Profile profile, File dir, TerminalGroup into, TerminalSession instead) {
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
        String title = instead != null ? instead.title : nameOf(dir);
        RP.post(() -> {
            try {
                TerminalSession s = TerminalSession.factory.start(chosen, dir);
                if (title != null) {
                    s.title = title;
                }
                SwingUtilities.invokeLater(() -> add(s, into, instead));
            } catch (Exception | LinkageError ex) {
                DialogDisplayer.getDefault().notifyLater(new NotifyDescriptor.Message(
                        "Cannot start " + chosen.name + ": " + ex.getMessage(), NotifyDescriptor.ERROR_MESSAGE));
            }
        });
    }

    private void add(TerminalSession s, TerminalGroup into, TerminalSession instead) {
        TerminalGroup g = into != null && groups.contains(into) ? into : new TerminalGroup();
        if (!groups.contains(g)) {
            groups.add(g);
        }
        int at = g.sessions.indexOf(instead);
        if (at < 0) {
            g.sessions.add(s);
        } else {
            g.sessions.set(at, s);
            instead.close();
        }
        follow(s);
        show(s);
        TerminalStore.save(this);
    }

    /** The terminal with the keyboard is the selected one. */
    private void follow(TerminalSession s) {
        io.github.chris2011.netbeans.plugins.vscodelook.scm.ScmView.of(ProjectScope.of(this)); // notices what Git does in it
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
    }

    // ---- over a restart ----------------------------------------------------------------------------

    /** The terminals of the last session are being started. */
    private boolean restoring;

    boolean isRestoring() {
        return restoring;
    }

    /** What {@link #restore} needs, for {@link TerminalStore}. */
    java.util.Map<String, Object> state() {
        List<Object> all = new ArrayList<>();
        for (TerminalGroup g : groups) {
            List<Object> group = new ArrayList<>();
            for (TerminalSession s : g.sessions) {
                group.add(java.util.Map.of("title", s.title, "shell", s.profile.name, "dir", String.valueOf(s.cwd),
                        "text", s.text.get()));
            }
            all.add(group);
        }
        return java.util.Map.of("shown", isOpened(), "focused", sessions().indexOf(focused), "groups", all);
    }

    /** Starts the terminals of {@code state} in the background; the panel is shown if it was, without the keyboard. */
    void restore(java.util.Map<?, ?> state) {
        restoring = true;
        RP.post(() -> {
            List<TerminalGroup> back = new ArrayList<>();
            for (Object group : TerminalStore.list(state.get("groups"))) {
                TerminalGroup g = new TerminalGroup();
                for (Object o : TerminalStore.list(group)) {
                    java.util.Map<?, ?> t = (java.util.Map<?, ?>) o;
                    TerminalProfiles.Profile profile = TerminalProfiles.named(String.valueOf(t.get("shell")));
                    try {
                        TerminalSession s = TerminalSession.factory.start(profile, new File(String.valueOf(t.get("dir"))));
                        s.title = String.valueOf(t.get("title"));
                        List<String> text = new ArrayList<>();
                        TerminalStore.list(t.get("text")).forEach(line -> text.add(String.valueOf(line)));
                        s.past.accept(text);
                        g.sessions.add(s);
                    } catch (Exception | LinkageError ex) {
                        java.util.logging.Logger.getLogger(TerminalPanel.class.getName()).log(java.util.logging.Level.INFO,
                                "Terminal of the last session not started: " + profile.name, ex);
                    }
                }
                if (!g.sessions.isEmpty()) {
                    back.add(g);
                }
            }
            SwingUtilities.invokeLater(() -> restored(back, state));
        });
    }

    private void restored(List<TerminalGroup> back, java.util.Map<?, ?> state) {
        restoring = false;
        groups.addAll(0, back);
        back.forEach(g -> g.sessions.forEach(this::follow));
        List<TerminalSession> all = sessions();
        if (focused == null && !all.isEmpty()) { // else the user opened one meanwhile
            int at = state.get("focused") instanceof Number ? ((Number) state.get("focused")).intValue() : 0;
            select(all.get(Math.max(0, Math.min(at, all.size() - 1))));
            if (host != null && Boolean.TRUE.equals(state.get("shown"))) {
                host.show(false);
            }
        } else {
            updateList();
        }
        TerminalStore.save(this);
    }

    public void rename(TerminalSession s, String title) {
        if (s != null && title != null && !title.isBlank()) {
            s.title = title.trim();
            namesChanged();
            TerminalStore.save(this);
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
        TerminalStore.save(this);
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
        select(s);
        s.component.requestFocusInWindow();
    }

    private void select(TerminalSession s) {
        focused = s;
        active = groupOf(s);
        rebuild();
        adjusting = true;
        try {
            list.setSelectedValue(s, true);
        } finally {
            adjusting = false;
        }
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
        namesChanged();
        boolean showList = listModel.size() > 1; // VS Code shows the list only with several terminals
        body.getRightComponent().setVisible(showList);
        body.setDividerSize(showList ? 4 : 0);
        placeList();
    }

    /** The list is as wide as the user last made it, in every window and after a restart. */
    private void placeList() {
        if (body.getRightComponent().isVisible() && getWidth() > 0) {
            body.setDividerLocation(Math.max(200, getWidth() - Settings.prefs().getInt(LIST_WIDTH, 220)));
        }
    }

    /** Keeps the width when the user lets go of the divider; a new look and feel makes a new one. */
    private void watchDivider() {
        ((BasicSplitPaneUI) body.getUI()).getDivider().addMouseListener(new MouseAdapter() {
            @Override
            public void mouseReleased(MouseEvent e) {
                SwingUtilities.invokeLater(() -> // the split pane moves it first
                        Settings.prefs().putInt(LIST_WIDTH, getWidth() - body.getDividerLocation()));
            }
        });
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
