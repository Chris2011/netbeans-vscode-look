package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons;
import io.github.chris2011.netbeans.plugins.vscodelook.common.StyledText;
import io.github.chris2011.netbeans.plugins.vscodelook.search.SearchView;
import io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalPanel;
import java.awt.Component;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.JPopupMenu;
import javax.swing.ListCellRenderer;
import javax.swing.SwingUtilities;

/** The repository list above the changes (SPEC.md 2d): name, branch, count; context menu; scrolls in its section. */
public final class RepositoryList {

    private RepositoryList() {
    }

    /** Name, branch, number of changes. */
    private static final class Cell implements ListCellRenderer<GitChanges.State> {
        private final StyledText cell = new StyledText();
        private final Icon icon = ActivityIcons.text("git", 18);

        Cell() {
            cell.setOpaque(true);
            cell.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends GitChanges.State> list, GitChanges.State s, int index,
                boolean selected, boolean focus) {
            int n = s.staged.size() + s.changes.size();
            cell.setFont(list.getFont());
            cell.setBackground(selected ? list.getSelectionBackground() : list.getBackground());
            cell.setForeground(selected ? list.getSelectionForeground() : list.getForeground());
            return cell.clear(icon).add(s.root.getName(), null, true).add("  \u2387 " + s.branch, SearchView.mutedColor(), false)
                    .end(s.note != null ? "\u2026" : n == 0 ? "" : String.valueOf(n), ScmView.color('M'));
        }
    }

    public static JComponent create(ScmView view, List<GitChanges.State> states, GitChanges.State current) {
        DefaultListModel<GitChanges.State> model = new DefaultListModel<>();
        states.forEach(model::addElement);
        JList<GitChanges.State> list = new JList<>(model);
        list.setVisibleRowCount(Math.min(states.size(), 6));
        list.setSelectedValue(current, false);
        list.setCellRenderer(new Cell());
        list.setPrototypeCellValue(states.get(0)); // all rows alike
        list.addListSelectionListener(e -> {
            GitChanges.State s = list.getSelectedValue();
            if (!e.getValueIsAdjusting() && s != null && s != current) {
                SwingUtilities.invokeLater(() -> view.select(s.root));
            }
        });
        list.addMouseListener(new MouseAdapter() {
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
                GitChanges.State s = model.get(row);
                JPopupMenu menu = new JPopupMenu();
                menu.add(ScmView.item("Open in Integrated Terminal", () -> TerminalPanel.openIn(s.root)));
                menu.add(ScmView.item("Refresh", view::refresh));
                menu.show(list, e.getX(), e.getY());
            }
        });
        javax.swing.JScrollPane scroll = new javax.swing.JScrollPane(list);
        scroll.setBorder(javax.swing.BorderFactory.createEmptyBorder());
        return scroll;
    }
}
