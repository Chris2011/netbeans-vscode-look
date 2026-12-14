package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalPanel;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import javax.swing.DefaultListModel;
import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;

/** The repository list above the changes (SPEC.md 2d): name, branch, count; context menu; scrolls in its section. */
public final class RepositoryList {

    private RepositoryList() {
    }

    public static JComponent create(ScmView view, List<GitChanges.State> states, GitChanges.State current) {
        DefaultListModel<GitChanges.State> model = new DefaultListModel<>();
        states.forEach(model::addElement);
        JList<GitChanges.State> list = new JList<>(model);
        list.setVisibleRowCount(Math.min(states.size(), 6));
        list.setSelectedValue(current, false);
        list.setCellRenderer(new RepositoryCell());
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
