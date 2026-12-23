package io.github.chris2011.netbeans.plugins.vscodelook.panel;

import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;
import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JToggleButton;
import javax.swing.JToolBar;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.event.ChangeListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import org.netbeans.swing.etable.ETable;
import org.netbeans.swing.etable.ETableColumn;
import org.netbeans.swing.etable.ETableColumnModel;
import org.openide.awt.NotificationDisplayer.Category;
import org.openide.awt.NotificationDisplayer.Priority;
import org.openide.awt.QuickSearch;
import org.openide.util.ImageUtilities;
import org.openide.util.Utilities;

/**
 * The Notifications of a project window, looking and working like NetBeans' own window (Apache NetBeans,
 * {@code NotificationCenterTopComponent}), which exists once, in the main window: a tool bar with Quick Filter and the
 * category filter at the left, the table (Priority, Message, Date Created, Category; unread ones bold, newest first)
 * with the quick search below it, the details of the selected one at the right, the same context menu and keys. The
 * notifications come from {@link NotificationLog}; read, deleted and new ones show in every window.
 */
public final class NotificationsView extends JPanel {

    private static final String RES = "org/netbeans/modules/notifications/resources/";
    static final int PRIORITY = 0;
    static final int MESSAGE = 1;
    static final int DATE = 2;
    static final int CATEGORY = 3;

    private final Model model = new Model();
    private final ETable table = new ETable(model);
    private final JScrollPane tableScroll = new JScrollPane(table);
    private final JSplitPane split = new JSplitPane();
    private final JPanel details = new JPanel(new GridLayout(1, 1));
    private final JLabel noDetails = new JLabel("Select a notification to see details", SwingConstants.CENTER);
    private final JPanel searchPanel = new JPanel(new GridBagLayout());
    private final JToggleButton searchButton;
    private final FilterButton filterButton = new FilterButton();
    private final QuickSearch quickSearch;
    private final Timer detailsTimer = new Timer(300, e -> showDetails());
    private final Timer datesTimer = new Timer(60000, e -> table.repaint()); // "5 minutes ago" grows older
    private final IntConsumer count;
    private final ChangeListener changes = e -> SwingUtilities.invokeLater(this::refresh);
    private String text = "";
    private Category category;
    private ETableColumn priority;
    private ETableColumn message;
    private ETableColumn date;
    private ETableColumn cat;
    /** Laid out for a narrow panel; null: not laid out yet. */
    private Boolean narrow;

    /** {@code count} is told the number of notifications. */
    public NotificationsView(IntConsumer count) {
        super(new GridBagLayout());
        this.count = count;
        JToolBar tools = new JToolBar(SwingConstants.VERTICAL);
        tools.setFloatable(false);
        tools.setRollover(true);
        tools.setFocusable(false);
        searchButton = new JToggleButton(icon("find16.png"));
        searchButton.setToolTipText("Quick Filter");
        searchButton.setFocusable(false);
        searchButton.addActionListener(e -> setSearchVisible(searchButton.isSelected()));
        tools.add(searchButton);
        tools.add(filterButton);
        add(tools, new GridBagConstraints(0, 0, 1, 1, 0, 1, GridBagConstraints.NORTHWEST, GridBagConstraints.NONE,
                new Insets(0, 0, 0, 0), 0, 0));
        split.setContinuousLayout(true);
        add(split, new GridBagConstraints(1, 0, 1, 1, 1, 1, GridBagConstraints.NORTHWEST, GridBagConstraints.BOTH,
                new Insets(0, 0, 0, 0), 0, 0));

        initTable();
        JPanel left = new JPanel(new GridBagLayout());
        left.add(tableScroll, new GridBagConstraints(0, 0, 1, 1, 1, 1, GridBagConstraints.NORTHWEST, GridBagConstraints.BOTH,
                new Insets(0, 0, 0, 0), 0, 0));
        quickSearch = QuickSearch.attach(searchPanel, new GridBagConstraints(0, 0, 1, 1, 0, 0, GridBagConstraints.WEST,
                GridBagConstraints.NONE, new Insets(0, 0, 0, 0), 0, 0), new Filter(), true);
        searchPanel.add(new JLabel(), new GridBagConstraints(1, 0, 1, 1, 1, 0, GridBagConstraints.CENTER,
                GridBagConstraints.HORIZONTAL, new Insets(0, 0, 0, 0), 0, 0));
        left.add(searchPanel, new GridBagConstraints(0, 1, 1, 1, 1, 0, GridBagConstraints.SOUTH, GridBagConstraints.HORIZONTAL,
                new Insets(0, 0, 0, 0), 0, 0));
        split.setLeftComponent(left);

        Color bg = UIManager.getColor("Table.background");
        details.setBackground(bg == null ? Color.WHITE : new Color(bg.getRed(), bg.getGreen(), bg.getBlue()));
        noDetails.setFont(noDetails.getFont().deriveFont(Font.ITALIC));
        noDetails.setEnabled(false);
        JScrollPane detailsScroll = new JScrollPane(details);
        detailsScroll.getVerticalScrollBar().setUnitIncrement(10);
        detailsScroll.getHorizontalScrollBar().setUnitIncrement(10);
        split.setRightComponent(detailsScroll);

        detailsTimer.setRepeats(false);
        addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentResized(java.awt.event.ComponentEvent e) {
                arrange();
            }
        });
        setSearchVisible(false);
        NotificationLog.addChangeListener(changes);
        refresh();
        showDetails();
    }

    private static Icon icon(String name) {
        Icon i = ImageUtilities.loadImageIcon(RES + name, false); // NetBeans' icons of this window
        return i != null ? i : io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons.text("search", 16);
    }

    private void initTable() {
        table.setRowSelectionAllowed(true);
        table.setColumnSelectionAllowed(false);
        table.getTableHeader().setResizingAllowed(true);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_NEXT_COLUMN);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        ETableColumnModel columns = (ETableColumnModel) table.getColumnModel();
        priority = column(columns, PRIORITY, "Priority", new PriorityCell());
        message = column(columns, MESSAGE, "Message", new Cell());
        date = column(columns, DATE, "Date Created", new DateCell());
        columns.setColumnSorted(date, false, 1); // newest first
        cat = column(columns, CATEGORY, "Category", new CategoryCell());
        table.getSelectionModel().addListSelectionListener(e -> detailsTimer.restart());
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (SwingUtilities.isRightMouseButton(e)) {
                    int r = table.rowAtPoint(e.getPoint());
                    if (r >= 0 && r < table.getRowCount()) {
                        table.setRowSelectionInterval(r, r);
                    } else {
                        table.clearSelection();
                    }
                    NotificationLog.Entry n = selected();
                    Utilities.actionsToPopup(n == null ? globalActions() : actions(n), table).show(table, e.getX(), e.getY());
                }
            }
        });
        table.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "delete");
        table.getActionMap().put("delete", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                NotificationLog.Entry n = selected();
                if (n != null) {
                    n.clear();
                }
            }
        });
        table.addKeyListener(new java.awt.event.KeyAdapter() { // typing starts the quick filter, as in NetBeans
            @Override
            public void keyTyped(KeyEvent e) {
                quickSearch.processKeyEvent(e);
            }

            @Override
            public void keyPressed(KeyEvent e) {
                quickSearch.processKeyEvent(e);
            }

            @Override
            public void keyReleased(KeyEvent e) {
                quickSearch.processKeyEvent(e);
            }
        });
    }

    private static ETableColumn column(ETableColumnModel columns, int index, String title, DefaultTableCellRenderer cell) {
        ETableColumn c = (ETableColumn) columns.getColumn(index);
        c.setHeaderValue(title);
        c.setCellRenderer(cell);
        return c;
    }

    @Override
    public void addNotify() {
        super.addNotify();
        datesTimer.restart();
    }

    @Override
    public void removeNotify() {
        datesTimer.stop();
        super.removeNotify();
    }

    /** Below this width the details go under the table, and the table keeps Message and Date Created. */
    private static final int NARROW = 600;

    /**
     * NetBeans' layout where there is room for it (the panel at the bottom); in the narrow panel at the right the
     * messages would shrink to "...": there the details, which name priority and category, are below the table.
     */
    void arrange() {
        boolean now = getWidth() < NARROW;
        if (getWidth() == 0 || narrow != null && narrow == now) {
            return;
        }
        narrow = now;
        ETableColumnModel columns = (ETableColumnModel) table.getColumnModel();
        columns.setColumnHidden(priority, now);
        columns.setColumnHidden(cat, now);
        split.setOrientation(now ? JSplitPane.VERTICAL_SPLIT : JSplitPane.HORIZONTAL_SPLIT);
        split.setResizeWeight(0.6);
        validate();
        split.setDividerLocation(0.6);
        split.validate();
        sizeColumns();
    }

    /** As NetBeans: Priority as wide as its title, Date 15 and Category 7 characters, Message the rest. */
    private void sizeColumns() {
        FontMetrics fm = tableScroll.getFontMetrics(tableScroll.getFont().deriveFont(Font.BOLD));
        int ch = fm.charWidth('A');
        int inset = 10;
        priority.setPreferredWidth(fm.stringWidth(String.valueOf(priority.getHeaderValue())) + inset);
        date.setPreferredWidth((narrow ? 11 : 15) * ch + inset);
        cat.setPreferredWidth(7 * ch + inset);
        Insets in = tableScroll.getBorder() == null ? new Insets(0, 0, 0, 0) : tableScroll.getBorder().getBorderInsets(tableScroll);
        int rest = tableScroll.getParent().getWidth() - in.left - in.right - 3 * table.getColumnModel().getColumnMargin()
                - date.getPreferredWidth() - (narrow ? 0 : priority.getPreferredWidth() + cat.getPreferredWidth());
        message.setPreferredWidth(Math.max(60, rest));
    }

    /** Tells the number again (the listener was not ready while this was made). */
    public void dispatchCount() {
        count.accept(entries().size());
    }

    public void dispose() {
        NotificationLog.removeChangeListener(changes);
        datesTimer.stop();
        detailsTimer.stop();
    }

    // ---- content --------------------------------------------------------------------------------------

    /** All but the exceptions of other project windows. */
    private List<NotificationLog.Entry> entries() {
        List<NotificationLog.Entry> own = new ArrayList<>(NotificationLog.entries());
        own.removeIf(e -> !e.isFor(this));
        return own;
    }

    private void refresh() {
        NotificationLog.Entry keep = selected();
        List<NotificationLog.Entry> shown = new ArrayList<>();
        for (NotificationLog.Entry n : entries()) {
            if ((category == null || category.equals(n.category))
                    && (text.isEmpty() || n.title.toLowerCase(Locale.ROOT).contains(text.toLowerCase(Locale.ROOT)))) {
                shown.add(n);
            }
        }
        model.set(shown);
        int row = keep == null ? -1 : shown.indexOf(keep);
        if (row >= 0) {
            int view = table.convertRowIndexToView(row);
            table.getSelectionModel().setSelectionInterval(view, view);
        } else if (keep != null) {
            showDetails();
        }
        filterButton.setSelected(category != null);
        count.accept(entries().size());
    }

    private NotificationLog.Entry selected() {
        int row = table.getSelectedRow();
        int index = row < 0 ? -1 : table.convertRowIndexToModel(row);
        return index >= 0 && index < model.rows.size() ? model.rows.get(index) : null;
    }

    private void showDetails() {
        NotificationLog.Entry n = selected();
        details.removeAll();
        if (n != null) {
            n.markAsRead(true);
            details.add(content(n));
        } else {
            details.add(noDetails);
        }
        details.revalidate();
        details.repaint();
    }

    /** Title with icon (bold), priority and category, the details text (a link when it has an action), the date. */
    private static JComponent content(NotificationLog.Entry n) {
        JPanel p = new JPanel(new GridBagLayout());
        p.setOpaque(false);
        JLabel title = new JLabel("<html>" + n.title, n.icon, SwingConstants.LEADING);
        title.setFont(title.getFont().deriveFont(Font.BOLD));
        p.add(title, new GridBagConstraints(0, 0, 3, 1, 1, 0, GridBagConstraints.WEST, GridBagConstraints.HORIZONTAL, new Insets(5, 5, 3, 3), 0, 0));
        p.add(labelled("Priority:", new JLabel(n.priority.getIcon()), new JLabel(n.priority.name())),
                new GridBagConstraints(0, 1, 1, 1, 0, 0, GridBagConstraints.WEST, GridBagConstraints.NONE, new Insets(5, 10, 3, 3), 0, 0));
        p.add(labelled("Category:", new JLabel(n.category.getDisplayName())),
                new GridBagConstraints(1, 1, 2, 1, 0, 0, GridBagConstraints.WEST, GridBagConstraints.NONE, new Insets(5, 10, 3, 3), 0, 0));
        JComponent details = !n.text.isEmpty() ? detailsText(n) : n.details() != null ? DetailsCopy.of(n.details()) : null;
        if (details != null) {
            p.add(details, new GridBagConstraints(0, 2, 3, 1, 1, 0, GridBagConstraints.WEST, GridBagConstraints.BOTH, new Insets(10, 10, 3, 3), 0, 0));
        }
        p.add(new JLabel(), new GridBagConstraints(2, 3, 1, 1, 1, 1, GridBagConstraints.CENTER, GridBagConstraints.NONE, new Insets(0, 0, 0, 0), 0, 0));
        p.add(new JLabel(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(n.created.getTime())),
                new GridBagConstraints(2, 4, 3, 1, 0, 0, GridBagConstraints.EAST, GridBagConstraints.NONE, new Insets(3, 3, 3, 3), 0, 0));
        return p;
    }

    private static JComponent labelled(String label, JLabel... values) {
        JPanel p = new JPanel(new GridBagLayout());
        p.setOpaque(false);
        p.add(new JLabel(label), new GridBagConstraints(0, 0, 1, 1, 0, 0, GridBagConstraints.WEST, GridBagConstraints.NONE, new Insets(0, 0, 0, 5), 0, 0));
        for (int i = 0; i < values.length; i++) {
            p.add(values[i], new GridBagConstraints(i + 1, 0, 1, 1, 0, 0, GridBagConstraints.WEST, GridBagConstraints.NONE,
                    new Insets(0, i == 0 ? 0 : 3, 0, 0), 0, 0));
        }
        p.add(new JLabel(), new GridBagConstraints(values.length + 1, 0, 1, 1, 1, 1, GridBagConstraints.WEST, GridBagConstraints.NONE, new Insets(0, 0, 0, 0), 0, 0));
        return p;
    }

    private static JComponent detailsText(NotificationLog.Entry n) {
        String html = (n.action == null ? "<html>" : "<html><a href=\"_blank\">") + esc(n.text);
        if (n.action == null) {
            return new JLabel(html);
        }
        JButton b = new JButton(html);
        b.setFocusable(false);
        b.setBorder(BorderFactory.createEmptyBorder());
        b.setBorderPainted(false);
        b.setFocusPainted(false);
        b.setOpaque(false);
        b.setContentAreaFilled(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        Color c = UIManager.getColor("nb.html.link.foreground");
        if (c != null) {
            b.setForeground(c);
        }
        b.addActionListener(e -> n.action.actionPerformed(new ActionEvent(b, ActionEvent.ACTION_PERFORMED, n.title)));
        return b;
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    // ---- actions, filters -------------------------------------------------------------------------------

    private Action[] actions(NotificationLog.Entry n) {
        return new Action[] {action("Mark as Unread", () -> n.markAsRead(false)), delete(n), null,
            action("Mark All as Read", () -> entries().forEach(e -> e.markAsRead(true))),
            action("Delete All", () -> entries().forEach(NotificationLog.Entry::clear))};
    }

    private Action[] globalActions() {
        return new Action[] {action("Mark All as Read", () -> entries().forEach(e -> e.markAsRead(true))),
            action("Delete All", () -> entries().forEach(NotificationLog.Entry::clear))};
    }

    private static Action delete(NotificationLog.Entry n) {
        Action a = action("Delete", n::clear);
        a.putValue(Action.ACCELERATOR_KEY, KeyStroke.getKeyStroke("DELETE"));
        return a;
    }

    private static Action action(String name, Runnable r) {
        return new AbstractAction(name) {
            @Override
            public void actionPerformed(ActionEvent e) {
                r.run();
            }
        };
    }

    private void setSearchVisible(boolean visible) {
        quickSearch.setAlwaysShown(visible);
        if (searchButton.isSelected() != visible) {
            searchButton.setSelected(visible);
        }
        revalidate();
        repaint();
    }

    /** Quick Filter: the messages containing the typed text. */
    private final class Filter implements QuickSearch.Callback {
        @Override
        public void quickSearchUpdate(String s) {
            text = s == null ? "" : s;
            refresh();
            if (!quickSearch.isAlwaysShown()) {
                setSearchVisible(true);
            }
        }

        @Override
        public void showNextSelection(boolean forward) {
            int n = table.getRowCount();
            if (n > 0) {
                int next = Math.floorMod(table.getSelectedRow() + (forward ? 1 : -1), n);
                table.getSelectionModel().setSelectionInterval(next, next);
            }
        }

        @Override
        public String findMaxPrefix(String prefix) {
            return prefix;
        }

        @Override
        public void quickSearchConfirmed() {
        }

        @Override
        public void quickSearchCanceled() {
            text = "";
            refresh();
            SwingUtilities.invokeLater(table::requestFocusInWindow);
        }
    }

    /** NetBeans' filter button: Show All or one category. */
    private final class FilterButton extends MenuToggleButton {
        FilterButton() {
            super(icon("filter.png"), icon("filter_rollover.png"), 4);
            setToolTipText("Click here to select a filter");
            addActionListener(e -> {
                if (!isSelected()) {
                    setCategory(null);
                } else {
                    setSelected(category != null);
                    getPopupMenu().show(this, 0, getHeight());
                }
            });
        }

        @Override
        protected JPopupMenu getPopupMenu() {
            JPopupMenu menu = new JPopupMenu();
            ButtonGroup group = new ButtonGroup();
            JRadioButtonMenuItem all = new JRadioButtonMenuItem("Show All", category == null);
            all.addActionListener(e -> setCategory(null));
            group.add(all);
            menu.add(all);
            menu.addSeparator();
            for (Category c : Category.getCategories()) {
                JRadioButtonMenuItem item = new JRadioButtonMenuItem(c.getDisplayName(), c.equals(category));
                item.addActionListener(e -> setCategory(c));
                group.add(item);
                menu.add(item);
            }
            return menu;
        }
    }

    private void setCategory(Category c) {
        category = c;
        refresh();
    }

    // ---- table -----------------------------------------------------------------------------------------------

    private static final class Model extends AbstractTableModel {
        List<NotificationLog.Entry> rows = List.of();

        void set(List<NotificationLog.Entry> next) {
            rows = next;
            fireTableDataChanged();
        }

        @Override
        public int getRowCount() {
            return rows.size();
        }

        @Override
        public int getColumnCount() {
            return 4;
        }

        @Override
        public Object getValueAt(int row, int column) {
            NotificationLog.Entry n = rows.get(row);
            switch (column) {
                case PRIORITY:
                    return n.priority;
                case DATE:
                    return n.created;
                case CATEGORY:
                    return n.category.getDisplayName();
                default:
                    return n.title;
            }
        }

        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    }

    /** Unread notifications in bold. */
    private class Cell extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean sel, boolean focus, int row, int column) {
            super.getTableCellRendererComponent(t, value, sel, focus, row, column);
            if (!entry(row).isRead()) {
                setFont(getFont().deriveFont(Font.BOLD));
            }
            return this;
        }

        NotificationLog.Entry entry(int row) {
            return model.rows.get(table.convertRowIndexToModel(row));
        }
    }

    private final class PriorityCell extends Cell {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean sel, boolean focus, int row, int column) {
            super.getTableCellRendererComponent(t, value, sel, focus, row, column);
            if (value instanceof Priority) {
                setIcon(((Priority) value).getIcon());
                setText("");
                setToolTipText(((Priority) value).name());
            }
            return this;
        }
    }

    private final class DateCell extends Cell {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean sel, boolean focus, int row, int column) {
            super.getTableCellRendererComponent(t, value, sel, focus, row, column);
            Calendar c = (Calendar) value;
            setText(when(c, Calendar.getInstance()));
            setToolTipText(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(c.getTime()));
            return this;
        }
    }

    private final class CategoryCell extends Cell {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean sel, boolean focus, int row, int column) {
            super.getTableCellRendererComponent(t, value, sel, focus, row, column);
            setToolTipText(entry(row).category.getDescription());
            return this;
        }
    }

    /** As NetBeans writes the date: "5 minutes ago", "Today at 14:03", "Yesterday at 9:12", else date and time. */
    static String when(Calendar c, Calendar now) {
        boolean sameWeek = c.get(Calendar.YEAR) == now.get(Calendar.YEAR) && c.get(Calendar.MONTH) == now.get(Calendar.MONTH)
                && c.get(Calendar.WEEK_OF_MONTH) == now.get(Calendar.WEEK_OF_MONTH);
        String time = DateFormat.getTimeInstance(DateFormat.SHORT).format(c.getTime());
        if (sameWeek && c.get(Calendar.DAY_OF_MONTH) == now.get(Calendar.DAY_OF_MONTH)) {
            int minutes = Math.abs(now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
                    - c.get(Calendar.HOUR_OF_DAY) * 60 - c.get(Calendar.MINUTE));
            minutes = Math.max(1, minutes);
            return minutes <= 60 ? minutes + (minutes == 1 ? " minute ago" : " minutes ago") : "Today at " + time;
        }
        if (sameWeek && c.get(Calendar.DAY_OF_MONTH) == now.get(Calendar.DAY_OF_MONTH) - 1) {
            return "Yesterday at " + time;
        }
        return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(c.getTime());
    }

    /** Rows as shown (tests, E2E): "HIGH|Title|5 minutes ago|Info|bold". */
    public List<String> rows() {
        List<String> out = new ArrayList<>();
        for (int r = 0; r < table.getRowCount(); r++) {
            NotificationLog.Entry n = model.rows.get(table.convertRowIndexToModel(r));
            out.add(n.priority + "|" + n.title + "|" + when(n.created, Calendar.getInstance()) + "|"
                    + n.category.getDisplayName() + (n.isRead() ? "" : "|bold"));
        }
        return out;
    }

    /** Shows the area of this view (Show Details of a toast). */
    private Runnable reveal = () -> { };

    public void onReveal(Runnable r) {
        reveal = r;
    }

    public void reveal() {
        reveal.run();
    }

    /** Selects the notification with this title and shows its details now; false when there is none (tests, E2E). */
    public boolean select(String title) {
        for (int r = 0; r < table.getRowCount(); r++) {
            if (model.rows.get(table.convertRowIndexToModel(r)).title.equals(title)) {
                table.getSelectionModel().setSelectionInterval(r, r);
                detailsTimer.stop();
                showDetails();
                return true;
            }
        }
        return false;
    }

    /** Width of the Message column (tests, E2E). */
    public int messageWidth() {
        return message.getWidth();
    }

    /** The details (tests, E2E). */
    public JPanel details() {
        return details;
    }

    /** Column titles (tests, E2E). */
    public List<String> columns() {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < table.getColumnCount(); i++) {
            out.add(String.valueOf(table.getColumnModel().getColumn(i).getHeaderValue()));
        }
        return out;
    }
}
