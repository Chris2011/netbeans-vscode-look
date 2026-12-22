package io.github.chris2011.netbeans.plugins.vscodelook.palette;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows;
import io.github.chris2011.netbeans.plugins.vscodelook.search.SearchView;

import java.awt.Component;
import java.awt.KeyboardFocusManager;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import org.openide.util.RequestProcessor;
import org.openide.windows.WindowManager;

/**
 * The command palette / Search Everywhere popup (SPEC.md 2b): centered at the top of the main window, an input with
 * prefixes, results in sections with highlighted matches, several actions per result. Searching runs off the EDT,
 * each keystroke cancels the previous search. Searches run side by side: one that does not stop (the Java index while
 * NetBeans scans) must not hold up the next, e.g. the commands of Ctrl+Shift+P.
 */
public final class Palette {

    public enum Mode { FILES, COMMANDS, EVERYWHERE }

    public static final RequestProcessor RP = new RequestProcessor(Palette.class.getName(), 4, true);
    private static final java.util.logging.Logger LOG = java.util.logging.Logger.getLogger(Palette.class.getName());
    public static final int MAX_ROWS = 14;
    public static final Deque<PaletteItem> RECENT = new ArrayDeque<>();

    /** The providers in section order, created on first use (the Java ones load the Java index); tests set them. */
    public static List<PaletteItem.Provider> providers;

    public static List<PaletteItem.Provider> providers() {
        if (providers == null) {
            providers = PaletteProviders.all();
        }
        return providers;
    }

    public static volatile Palette current;

    final JDialog dialog;
    public final JTextField field;
    final JList<Object> list;
    private final JLabel footer;
    private final Mode mode;
    private final Component previousFocus;
    private final ProjectScope scope;
    private volatile int generation;
    /** The running search; cancelled (its thread interrupted) by the next one. */
    private RequestProcessor.Task searching;
    /** Not null while the actions of one result are listed. */
    private PaletteItem actionsOf;

    private Palette(Mode mode, Window owner) {
        this.mode = mode;
        this.scope = ProjectScope.of(owner);
        this.previousFocus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getPermanentFocusOwner();
        dialog = new JDialog(owner);
        dialog.setUndecorated(true);
        dialog.setModalityType(java.awt.Dialog.ModalityType.MODELESS);
        PalettePanel view = new PalettePanel();
        field = view.field;
        list = view.list;
        footer = view.footer;

        field.putClientProperty("JTextField.placeholderText", placeholder(mode));
        // "> " stays as typed: FlatLaf would select all text on the first focus
        field.putClientProperty("JTextField.selectAllOnFocusPolicy", "never");
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Colors.color("Component.borderColor", "#3C3C3C", "#D8D8D8")),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)));
        field.setFont(field.getFont().deriveFont(field.getFont().getSize2D() + 1f));
        list.setCellRenderer(new PaletteRenderer());
        footer.setBorder(BorderFactory.createEmptyBorder(3, 10, 4, 10));
        footer.setForeground(Colors.color("VSCodeLook.descriptionForeground", "#8C8C8C", "#606060"));
        footer.setFont(footer.getFont().deriveFont(footer.getFont().getSize2D() - 1f));
        view.setBorder(BorderFactory.createLineBorder(Colors.color("PopupMenu.borderColor", "#454545", "#D8D8D8")));
        view.scroll.setBorder(BorderFactory.createEmptyBorder());
        dialog.setContentPane(view);

        bind("ESCAPE", () -> {
            if (actionsOf != null) {
                search();
            } else {
                close();
            }
        });
        bind("ENTER", () -> runSelected(false));
        bind("ctrl ENTER", () -> runSelected(true));
        bind("UP", () -> move(-1));
        bind("DOWN", () -> move(1));
        bind("PAGE_UP", () -> move(-MAX_ROWS));
        bind("PAGE_DOWN", () -> move(MAX_ROWS));
        field.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, 0), "palette.right");
        field.getActionMap().put("palette.right", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (field.getCaretPosition() == field.getText().length() && selected() != null && actionsOf == null) {
                    showActions(selected());
                } else {
                    field.setCaretPosition(Math.min(field.getText().length(), field.getCaretPosition() + 1));
                }
            }
        });
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                search();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                search();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                search();
            }
        });
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int row = list.locationToIndex(e.getPoint());
                if (row >= 0 && list.getModel().getElementAt(row) instanceof PaletteItem) {
                    list.setSelectedIndex(row);
                    PaletteItem item = (PaletteItem) list.getModel().getElementAt(row);
                    int state = SwingUtilities.isRightMouseButton(e) ? -1 : stateAt(row, item, e.getPoint());
                    if (state >= 0) { // a segment of a setting: that state, not the next one
                        item.toggle.select.accept(state);
                        list.repaint();
                        return;
                    }
                    runSelected(SwingUtilities.isRightMouseButton(e));
                }
            }
        });
        dialog.addWindowFocusListener(new WindowAdapter() {
            @Override
            public void windowLostFocus(WindowEvent e) {
                close();
            }
        });
    }

    public static String placeholder(Mode mode) {
        switch (mode) {
            case FILES:
                return "Search files by name (> commands, # symbols, : line, % text, ? help)";
            case COMMANDS:
                return "Type a command";
            default:
                return "Search everywhere: files, commands, preferences, types (? for prefixes)";
        }
    }

    private void bind(String key, Runnable r) {
        field.getInputMap().put(KeyStroke.getKeyStroke(key), "palette." + key);
        field.getActionMap().put("palette." + key, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                r.run();
            }
        });
    }

    // ---- opening ----------------------------------------------------------------------------------

    /** Opens the palette (or switches the open one) for {@code mode}. Call on the EDT. */
    public static void open(Mode mode) {
        open(mode, owner());
    }

    /** Opens it over a window (main or project window), searching that window's projects. */
    static void open(Mode mode, Window owner) {
        if (current != null) {
            current.close();
        }
        current = new Palette(mode, owner);
        current.show(owner);
        current.setRows(List.of("Searching…"));
        current.field.setText(mode == Mode.COMMANDS ? "> " : "");
        current.field.setCaretPosition(current.field.getText().length());
        current.search();
    }

    /** The project window the user is in (also from its panel window), else the main window. */
    static Window owner() {
        Window project = ProjectWindows.windowOf(KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow());
        return project != null ? project : WindowManager.getDefault().getMainWindow();
    }

    /** The projects the open palette searches: those of its window. */
    public static ProjectScope scope() {
        Palette p = current;
        return p == null ? ProjectScope.MAIN : p.scope;
    }

    /** The open palette, or null (tests, E2E). */
    public static Palette current() {
        return current;
    }

    /** Replaces the input (the Help items use it to switch to a prefix). */
    public static void retype(String text) {
        SwingUtilities.invokeLater(() -> {
            if (current != null) {
                current.field.setText(text);
                current.field.requestFocusInWindow();
            }
        });
    }

    private void show(Window owner) {
        Rectangle b = owner.getBounds();
        int width = Math.min(720, Math.max(460, (int) (b.width * 0.45)));
        int top = owner.getInsets().top > 0 ? owner.getInsets().top : 34; // below the title bar
        dialog.setBounds(b.x + (b.width - width) / 2, b.y + top + 2, width, 120);
        dialog.setVisible(true);
        field.requestFocusInWindow();
    }

    public void close() {
        generation++;
        if (searching != null) {
            searching.cancel();
        }
        dialog.dispose();
        if (current == this) {
            current = null;
        }
    }

    // ---- searching --------------------------------------------------------------------------------

    /** Starts a search for the current input; a running one stops at its next check. */
    void search() {
        actionsOf = null;
        String text = field.getText();
        char prefix = text.isEmpty() ? 0 : text.charAt(0);
        List<PaletteItem.Provider> chosen = new ArrayList<>();
        for (PaletteItem.Provider p : providers()) {
            if (prefix != 0 && p.prefix() == prefix) {
                chosen.add(p);
            }
        }
        boolean prefixed = !chosen.isEmpty();
        String query = prefixed ? text.substring(1).trim() : text.trim();
        if (!prefixed) {
            for (PaletteItem.Provider p : providers()) {
                if (mode == Mode.EVERYWHERE ? p.everywhere() : p.prefix() == 0) {
                    chosen.add(p);
                }
            }
        }
        int limit = prefixed || mode == Mode.FILES ? 60 : 6;
        int gen = ++generation;
        List<Object> head = new ArrayList<>();
        if (query.isEmpty() && prefix == '>') { // files have their own: the open and the closed ones
            head.add("Recently Used");
            for (PaletteItem r : RECENT) {
                if (r.scope == scope && chosen.stream().anyMatch(p -> p.group().equals(r.group))) {
                    head.add(r);
                }
            }
            if (head.size() == 1) {
                head.clear();
            }
        }
        if (searching != null) {
            searching.cancel(); // interrupts it if it runs: it may not look at the generation
        }
        searching = RP.post(() -> {
            List<Object> rows = new ArrayList<>(head);
            for (PaletteItem.Provider p : chosen) {
                if (gen != generation) {
                    return;
                }
                List<PaletteItem> items;
                try {
                    items = p.search(query, limit, () -> gen != generation);
                } catch (RuntimeException | LinkageError ex) {
                    if (gen == generation) {
                        LOG.log(java.util.logging.Level.INFO, "Palette provider failed: " + p.group(), ex);
                    }
                    items = List.of(); // one broken provider must not break the palette
                }
                if (!items.isEmpty()) {
                    String group = null;
                    for (PaletteItem i : items) { // files come in several sections
                        if (!i.group.equals(group)) {
                            group = i.group;
                            rows.add(group);
                        }
                        rows.add(i);
                    }
                    List<Object> partial = new ArrayList<>(rows);
                    SwingUtilities.invokeLater(() -> update(gen, partial, false));
                }
            }
            SwingUtilities.invokeLater(() -> update(gen, rows, true));
        });
    }

    private void update(int gen, List<Object> rows, boolean done) {
        if (gen != generation || actionsOf != null) {
            return;
        }
        if (done && rows.isEmpty()) {
            rows = List.of("No matching results");
        }
        setRows(rows);
    }

    private void setRows(List<Object> rows) {
        Object keep = list.getSelectedValue();
        DefaultListModel<Object> model = new DefaultListModel<>();
        model.addAll(rows);
        list.setModel(model);
        int select = keep == null ? -1 : rows.indexOf(keep);
        list.setSelectedIndex(select >= 0 ? select : firstItem(0, 1));
        int visible = Math.min(MAX_ROWS, Math.max(1, rows.size()));
        int rowHeight = Math.max(22, list.getFontMetrics(list.getFont()).getHeight() + 8);
        int height = field.getPreferredSize().height + footer.getPreferredSize().height + visible * rowHeight + 6;
        dialog.setSize(dialog.getWidth(), height);
        dialog.validate();
    }

    /** Rows of the list, for tests. */
    public List<Object> rows() {
        List<Object> rows = new ArrayList<>();
        for (int i = 0; i < list.getModel().getSize(); i++) {
            rows.add(list.getModel().getElementAt(i));
        }
        return rows;
    }

    // ---- selection and running ---------------------------------------------------------------------

    private int firstItem(int from, int step) {
        for (int i = from; i >= 0 && i < list.getModel().getSize(); i += step) {
            if (list.getModel().getElementAt(i) instanceof PaletteItem) {
                return i;
            }
        }
        return -1;
    }

    private void move(int delta) {
        int size = list.getModel().getSize();
        if (size == 0) {
            return;
        }
        int step = delta > 0 ? 1 : -1;
        int target = Math.max(0, Math.min(size - 1, list.getSelectedIndex() + delta));
        int found = firstItem(target, step);
        if (found < 0) {
            found = firstItem(target, -step);
        }
        if (found >= 0) {
            list.setSelectedIndex(found);
            list.ensureIndexIsVisible(found);
        }
    }

    /** The state of a setting's segments under {@code p}; -1 elsewhere. The row is laid out as painted. */
    int stateAt(int row, PaletteItem item, java.awt.Point p) {
        if (item.toggle == null) {
            return -1;
        }
        java.awt.Rectangle cell = list.getCellBounds(row, row);
        java.awt.Component c = list.getCellRenderer().getListCellRendererComponent(list, item, row, true, false);
        if (cell == null || !(c instanceof PaletteRenderer)) {
            return -1;
        }
        PaletteRenderer r = (PaletteRenderer) c;
        r.setBounds(cell);
        r.doLayout();
        r.east.doLayout();
        return r.toggle.stateAt(p.x - cell.x - r.east.getX() - r.toggle.getX());
    }

    PaletteItem selected() {
        Object v = list.getSelectedValue();
        return v instanceof PaletteItem ? (PaletteItem) v : null;
    }

    /** Enter runs the selected result's first action; {@code allActions} lists them all first. */
    void runSelected(boolean allActions) {
        PaletteItem item = selected();
        if (item == null || item.actions.isEmpty()) {
            return;
        }
        if (allActions && actionsOf == null && item.actions.size() > 1) {
            showActions(item);
            return;
        }
        if (item.toggle != null && actionsOf == null) { // a setting: switch it in place, keep the palette open
            item.toggle.next();
            list.repaint();
            return;
        }
        PaletteItem.Action action = item.actions.get(0);
        PaletteItem owner = actionsOf != null ? actionsOf : item;
        close();
        owner.scope = scope;
        remember(owner);
        // give the focus back first, so context actions see the window the user came from
        SwingUtilities.invokeLater(() -> {
            if (previousFocus != null && previousFocus.isShowing()) {
                previousFocus.requestFocusInWindow();
            }
            SwingUtilities.invokeLater(action.run);
        });
    }

    private void showActions(PaletteItem item) {
        actionsOf = item;
        List<Object> rows = new ArrayList<>();
        rows.add("Actions for " + item.label);
        for (PaletteItem.Action a : item.actions) {
            rows.add(new PaletteItem("Actions", a.name, "", "", 0, null, List.of(a)));
        }
        setRows(rows);
    }

    public static void remember(PaletteItem item) {
        if (item.toggle != null || "Help".equals(item.group) || "Go to Line".equals(item.group) || "Text".equals(item.group)) {
            return;
        }
        RECENT.removeIf(r -> r.scope == item.scope && r.key().equals(item.key()));
        PaletteItem recent = new PaletteItem(item.group, item.label, item.detail, item.hint, 0, null, item.actions).icon(item.icon);
        recent.scope = item.scope;
        RECENT.addFirst(recent);
        while (RECENT.size() > 12) {
            RECENT.removeLast();
        }
    }

    // ---- rendering ----------------------------------------------------------------------------------

    /** Keeps labels aligned when a row has no icon. */
    public static final javax.swing.Icon BLANK = new javax.swing.Icon() {
        @Override
        public void paintIcon(Component c, java.awt.Graphics g, int x, int y) {
        }

        @Override
        public int getIconWidth() {
            return 16;
        }

        @Override
        public int getIconHeight() {
            return 16;
        }
    };
}
