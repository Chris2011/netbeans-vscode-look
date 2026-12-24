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

/** The repository list above the changes (SPEC.md 2d): rows as in VS Code ({@link RepositoryRow}); context menu; scrolls in its section. */
public final class RepositoryList {

    private RepositoryList() {
    }

    public static JComponent create(ScmView view, List<GitChanges.State> states, GitChanges.State current) {
        DefaultListModel<GitChanges.State> model = new DefaultListModel<>();
        states.forEach(model::addElement);
        RepositoryRow row = new RepositoryRow();
        JList<GitChanges.State> list = new JList<>(model) {
            @Override
            public boolean getScrollableTracksViewportWidth() {
                return true; // the buttons are at the right edge of what is seen
            }

            @Override
            public String getToolTipText(MouseEvent e) {
                int i = locationToIndex(e.getPoint());
                return i < 0 ? null : RepositoryRow.tooltip(part(this, e, i), model.get(i));
            }
        };
        list.setVisibleRowCount(Math.min(states.size(), 6));
        list.setSelectedValue(current, false);
        list.setCellRenderer(row);
        list.setPrototypeCellValue(states.get(0)); // all rows alike
        list.addListSelectionListener(e -> {
            GitChanges.State s = list.getSelectedValue();
            if (!e.getValueIsAdjusting() && s != null && s != current) {
                SwingUtilities.invokeLater(() -> view.select(s.root));
            }
        });
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                popup(e);
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                int i = list.locationToIndex(e.getPoint());
                hover(i, i < 0 ? null : part(list, e, i));
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hover(-1, null);
            }

            private void hover(int i, RepositoryRow.Part part) {
                if (row.hoverRow != i || row.hover != part) {
                    row.hoverRow = i;
                    row.hover = part;
                    list.setCursor(java.awt.Cursor.getPredefinedCursor(part == null ? java.awt.Cursor.DEFAULT_CURSOR
                            : java.awt.Cursor.HAND_CURSOR));
                    list.repaint();
                }
            }

            @Override
            public void mouseClicked(MouseEvent e) {
                int i = list.locationToIndex(e.getPoint());
                RepositoryRow.Part part = i < 0 || !SwingUtilities.isLeftMouseButton(e) ? null : part(list, e, i);
                if (part != null) {
                    java.awt.Rectangle cell = list.getCellBounds(i, i);
                    java.awt.Rectangle at = RepositoryRow.boundsOf(part, model.get(i), list, cell.width, cell.height);
                    press(view, model.get(i), part, list, at.x, cell.y + cell.height);
                }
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
                menu(view, s).show(list, e.getX(), e.getY());
            }
        };
        list.addMouseListener(mouse);
        list.addMouseMotionListener(mouse);
        javax.swing.JScrollPane scroll = new javax.swing.JScrollPane(list);
        scroll.setBorder(javax.swing.BorderFactory.createEmptyBorder());
        return scroll;
    }

    private static RepositoryRow.Part part(JList<GitChanges.State> list, MouseEvent e, int index) {
        java.awt.Rectangle cell = list.getCellBounds(index, index);
        return cell == null || !cell.contains(e.getPoint()) ? null
                : RepositoryRow.partAt(list.getModel().getElementAt(index), list, e.getX() - cell.x, cell.width, cell.height);
    }

    private static JPopupMenu menu(ScmView view, GitChanges.State s) {
        JPopupMenu menu = new JPopupMenu();
        menu.add(ScmView.item("Open in Integrated Terminal", () -> TerminalPanel.openIn(s.root)));
        menu.add(ScmView.item("Refresh", () -> view.refresh(s.root)));
        menu.addSeparator();
        io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.HeaderActions.fill(menu, ScmHeaderActions.gitMenu(view, s));
        return menu;
    }

    private static void open(String url) {
        try {
            org.openide.awt.HtmlBrowser.URLDisplayer.getDefault().showURL(new java.net.URL(url));
        } catch (java.net.MalformedURLException ex) {
            org.openide.awt.StatusDisplayer.getDefault().setStatusText("No page " + url);
        }
    }

    /** A click on a button of a row. */
    private static void press(ScmView view, GitChanges.State s, RepositoryRow.Part part, JComponent list, int x, int y) {
        switch (part) {
            case BRANCH:
                javax.swing.Action a = ScmHeaderActions.switchBranch(s.root);
                if (a != null) {
                    a.actionPerformed(new java.awt.event.ActionEvent(list, java.awt.event.ActionEvent.ACTION_PERFORMED, ""));
                }
                break;
            case SYNC:
                view.synchronize(s);
                break;
            case PULL_REQUEST:
                if (s.pullRequest.published) {
                    open(s.pullRequest.url);
                } else { // GitHub knows nothing of the branch yet
                    view.publish(s, s.pullRequest.remote, () -> open(s.pullRequest.url));
                }
                break;
            default:
                menu(view, s).show(list, x, y);
        }
    }
}
