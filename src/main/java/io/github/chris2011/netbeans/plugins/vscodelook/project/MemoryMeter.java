package io.github.chris2011.netbeans.plugins.vscodelook.project;

import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.JProgressBar;
import javax.swing.Timer;

/** The memory bar of a project window's tool bar (NetBeans' own is one component): heap used of the maximum; a click collects. */
final class MemoryMeter extends JProgressBar {

    private static final int MB = 1024 * 1024;
    private final Timer timer = new Timer(1500, e -> update());

    MemoryMeter() {
        setStringPainted(true);
        setFocusable(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setToolTipText("Memory used; click to free unused memory");
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                System.gc();
                update();
            }
        });
        addHierarchyListener(e -> { // only while it is seen
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
                if (isShowing()) {
                    update();
                    timer.start();
                } else {
                    timer.stop();
                }
            }
        });
        update();
    }

    void update() {
        Runtime rt = Runtime.getRuntime();
        int max = (int) (rt.maxMemory() / MB);
        int used = (int) ((rt.totalMemory() - rt.freeMemory()) / MB);
        setMaximum(max);
        setValue(used);
        setString(used + " / " + max + " MB");
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(130, super.getPreferredSize().height);
    }

    @Override
    public Dimension getMaximumSize() {
        return getPreferredSize();
    }
}
