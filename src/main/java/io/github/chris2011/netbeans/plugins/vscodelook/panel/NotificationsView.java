package io.github.chris2011.netbeans.plugins.vscodelook.panel;

import io.github.chris2011.netbeans.plugins.vscodelook.search.SearchView;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.format.DateTimeFormatter;
import java.util.function.IntConsumer;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.ListCellRenderer;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeListener;

/** The notifications of the IDE in a project window: newest first, a click runs the action, Delete dismisses. */
public final class NotificationsView extends JPanel {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private final DefaultListModel<NotificationLog.Entry> model = new DefaultListModel<>();
    private final JList<NotificationLog.Entry> list = new JList<>(model) {
        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true; // long texts end with "...", the tooltip has all
        }

        @Override
        public String getToolTipText(MouseEvent e) {
            NotificationLog.Entry n = at(e);
            return n == null ? null : "<html><p width=360>" + SearchView.esc(plain(n.title)) + (n.text.isEmpty() ? ""
                    : "<br>" + SearchView.esc(plain(n.text)));
        }
    };
    private final JLabel empty = new JLabel("No notifications", SwingConstants.CENTER);
    private final JScrollPane scroll = new JScrollPane(list);
    private final IntConsumer count;
    private final ChangeListener changes = e -> SwingUtilities.invokeLater(this::refresh);

    /** {@code count} is told the number of notifications. */
    public NotificationsView(IntConsumer count) {
        super(new BorderLayout());
        this.count = count;
        empty.setEnabled(false);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        list.setCellRenderer(new Cell());
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                NotificationLog.Entry n = at(e);
                list.setCursor(Cursor.getPredefinedCursor(n != null && n.action != null ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
            }

            @Override
            public void mouseClicked(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e)) {
                    run(at(e));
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
        };
        list.addMouseListener(mouse);
        list.addMouseMotionListener(mouse);
        key(KeyEvent.VK_ENTER, () -> run(list.getSelectedValue()));
        key(KeyEvent.VK_DELETE, () -> list.getSelectedValuesList().forEach(NotificationLog.Entry::clear));
        NotificationLog.addChangeListener(changes);
        refresh();
    }

    /** Tells the number again (the listener was not ready while this was made). */
    public void dispatchCount() {
        count.accept(model.size());
    }

    public void dispose() {
        NotificationLog.removeChangeListener(changes);
    }

    private void key(int code, Runnable r) {
        String name = "notifications." + code;
        list.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(code, 0), name);
        list.getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                r.run();
            }
        });
    }

    private NotificationLog.Entry at(MouseEvent e) {
        int row = list.locationToIndex(e.getPoint());
        return row >= 0 && list.getCellBounds(row, row).contains(e.getPoint()) ? model.get(row) : null;
    }

    private void run(NotificationLog.Entry n) {
        if (n != null && n.action != null) {
            n.action.actionPerformed(new ActionEvent(list, ActionEvent.ACTION_PERFORMED, n.title));
        }
    }

    private void popup(MouseEvent e) {
        if (!e.isPopupTrigger() || model.isEmpty()) {
            return;
        }
        NotificationLog.Entry n = at(e);
        JPopupMenu menu = new JPopupMenu();
        if (n != null) {
            list.setSelectedValue(n, false);
            menu.add(item("Dismiss", n::clear));
        }
        menu.add(item("Dismiss All", () -> NotificationLog.entries().forEach(NotificationLog.Entry::clear)));
        menu.show(list, e.getX(), e.getY());
    }

    private static JMenuItem item(String text, Runnable r) {
        JMenuItem i = new JMenuItem(text);
        i.addActionListener(e -> r.run());
        return i;
    }

    private void refresh() {
        model.clear();
        NotificationLog.entries().forEach(model::addElement);
        Component now = model.isEmpty() ? empty : scroll;
        if (getComponentCount() == 0 || getComponent(0) != now) {
            removeAll();
            add(now);
            revalidate();
            repaint();
        }
        count.accept(model.size());
    }

    /** Icon, title and time, below it the details. */
    private static final class Cell extends JPanel implements ListCellRenderer<NotificationLog.Entry> {
        private final JLabel icon = new JLabel();
        private final JLabel title = new JLabel();
        private final JLabel details = new JLabel();
        private final JLabel time = new JLabel();

        Cell() {
            super(new BorderLayout(8, 0));
            setBorder(BorderFactory.createEmptyBorder(5, 8, 5, 8));
            icon.setVerticalAlignment(SwingConstants.TOP);
            time.setVerticalAlignment(SwingConstants.TOP);
            time.setEnabled(false);
            add(icon, BorderLayout.WEST);
            JPanel text = new JPanel();
            text.setLayout(new javax.swing.BoxLayout(text, javax.swing.BoxLayout.Y_AXIS));
            text.setOpaque(false);
            text.add(title);
            text.add(details);
            add(text, BorderLayout.CENTER);
            add(time, BorderLayout.EAST);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends NotificationLog.Entry> l, NotificationLog.Entry n,
                int index, boolean selected, boolean focus) {
            setBackground(selected ? l.getSelectionBackground() : l.getBackground());
            title.setForeground(selected ? l.getSelectionForeground() : l.getForeground());
            icon.setIcon(n.icon);
            title.setText(plain(n.title));
            details.setForeground(java.awt.Color.decode(SearchView.muted()));
            details.setText(plain(n.text));
            details.setVisible(!details.getText().isEmpty());
            time.setText(n.time.format(TIME));
            return this;
        }
    }

    /** Without HTML tags. */
    private static String plain(String s) {
        return s.replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").trim();
    }
}
