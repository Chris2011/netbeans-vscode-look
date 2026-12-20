package io.github.chris2011.netbeans.plugins.vscodelook.project;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.HierarchyEvent;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.Timer;
import javax.swing.event.ListDataEvent;
import javax.swing.event.ListDataListener;
import org.netbeans.modules.progress.spi.Controller;
import org.netbeans.modules.progress.spi.InternalHandle;
import org.netbeans.modules.progress.spi.TaskModel;

/**
 * Running tasks in a project window's status bar (NetBeans' progress bar is one component, in the main window): the
 * task NetBeans shows as selected, with its progress; read from the public progress SPI ({@link TaskModel}).
 */
final class ProgressLine extends JPanel {

    private final JLabel name = new JLabel();
    private final JProgressBar bar = new JProgressBar(0, 100);
    private final Timer timer = new Timer(400, e -> update()); // progress itself is not an event of the model
    private final ListDataListener tasks = new ListDataListener() {
        @Override
        public void intervalAdded(ListDataEvent e) {
            javax.swing.SwingUtilities.invokeLater(ProgressLine.this::update);
        }

        @Override
        public void intervalRemoved(ListDataEvent e) {
            javax.swing.SwingUtilities.invokeLater(ProgressLine.this::update);
        }

        @Override
        public void contentsChanged(ListDataEvent e) {
            javax.swing.SwingUtilities.invokeLater(ProgressLine.this::update);
        }
    };

    ProgressLine() {
        super(new BorderLayout(6, 0));
        setOpaque(false);
        io.github.chris2011.netbeans.plugins.vscodelook.theme.LookRefresh.with(name, () -> name.setForeground(
                io.github.chris2011.netbeans.plugins.vscodelook.common.Colors.color("StatusBar.foreground", "#CCCCCC", "#202020")));
        bar.setPreferredSize(new Dimension(120, 10));
        bar.setBorder(BorderFactory.createEmptyBorder(5, 0, 5, 0));
        add(name, BorderLayout.CENTER);
        add(bar, BorderLayout.EAST);
        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
                update();
            }
        });
        update();
    }

    private static TaskModel model() {
        return Controller.getDefault().getModel();
    }

    @Override
    public void addNotify() {
        super.addNotify();
        model().addListDataListener(tasks);
    }

    @Override
    public void removeNotify() {
        model().removeListDataListener(tasks);
        timer.stop();
        super.removeNotify();
    }

    void update() {
        InternalHandle h = isShowing() ? model().getSelectedHandle() : null;
        boolean running = h != null && h.getState() == InternalHandle.STATE_RUNNING;
        name.setVisible(running);
        bar.setVisible(running);
        if (!running) {
            timer.stop();
            return;
        }
        int n = model().getSize();
        name.setText(h.getDisplayName() + (n > 1 ? "  (+" + (n - 1) + ")" : ""));
        double done = h.getPercentageDone();
        bar.setIndeterminate(h.getTotalUnits() <= 0 || done < 0);
        bar.setValue((int) Math.max(0, Math.min(100, done)));
        timer.start();
    }

    /** Shown task (tests, E2E). */
    String text() {
        return name.isVisible() ? name.getText() : "";
    }
}
