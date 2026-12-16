package io.github.chris2011.netbeans.plugins.vscodelook.panel;

import java.awt.BorderLayout;
import java.awt.KeyboardFocusManager;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.JToolBar;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import org.openide.windows.IOContainer;

/**
 * A second Output: the output tabs of one project window. NetBeans' own Output window exists once; its tabs (builds,
 * runs) can live in any {@link IOContainer}, and {@link OutputRouter} puts those used from a project window here.
 */
public final class OutputView extends JPanel implements IOContainer.Provider {

    private final JTabbedPane tabs = new JTabbedPane(JTabbedPane.TOP, JTabbedPane.SCROLL_TAB_LAYOUT);
    private final JToolBar tools = new JToolBar(SwingConstants.VERTICAL);
    private final JLabel empty = new JLabel("Builds and runs started in this window show their output here.", SwingConstants.CENTER);
    private final Map<JComponent, IOContainer.CallBacks> callbacks = new LinkedHashMap<>();
    private final Map<JComponent, Action[]> actions = new HashMap<>();
    /** Brings this view to the front in its window. */
    private final Runnable reveal;
    private JComponent shown;
    private boolean active;

    private final java.beans.PropertyChangeListener focus = e -> {
        boolean now = isActivated();
        if (now != active) {
            active = now;
            IOContainer.CallBacks c = callbacks.get(shown);
            if (c != null) {
                if (now) {
                    c.activated();
                } else {
                    c.deactivated();
                }
            }
        }
    };

    public OutputView(Runnable reveal) {
        super(new BorderLayout());
        this.reveal = reveal;
        tools.setFloatable(false);
        tools.setBorder(BorderFactory.createEmptyBorder(2, 2, 2, 2));
        empty.setEnabled(false);
        tabs.setBorder(BorderFactory.createEmptyBorder());
        tabs.putClientProperty("JTabbedPane.tabClosable", true);
        tabs.putClientProperty("JTabbedPane.tabCloseToolTipText", "Close");
        tabs.putClientProperty("JTabbedPane.tabCloseCallback",
                (BiConsumer<JTabbedPane, Integer>) (t, i) -> remove((JComponent) t.getComponentAt(i)));
        tabs.addChangeListener(e -> selectionChanged());
        add(empty);
    }

    @Override
    public void addNotify() {
        super.addNotify();
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addPropertyChangeListener("permanentFocusOwner", focus);
    }

    @Override
    public void removeNotify() {
        KeyboardFocusManager.getCurrentKeyboardFocusManager().removePropertyChangeListener("permanentFocusOwner", focus);
        super.removeNotify();
    }

    private void selectionChanged() {
        JComponent now = getSelected();
        if (now == shown) {
            return;
        }
        shown = now;
        updateTools();
        IOContainer.CallBacks c = callbacks.get(now);
        if (c != null) {
            c.selected();
        }
    }

    private void updateTools() {
        tools.removeAll();
        for (Action a : actions.getOrDefault(shown, new Action[0])) {
            JButton b = tools.add(a);
            b.setFocusable(false);
        }
        tools.setVisible(tools.getComponentCount() > 0);
        tools.revalidate();
        tools.repaint();
    }

    // ---- IOContainer.Provider: the same contract as NetBeans' Output window ------------------------------

    @Override
    public void open() {
        reveal.run();
    }

    @Override
    public void requestActive() {
        reveal.run();
        if (getSelected() != null) {
            getSelected().requestFocusInWindow();
        }
    }

    @Override
    public void requestVisible() {
        reveal.run();
    }

    @Override
    public boolean isActivated() {
        java.awt.Component c = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        return c != null && SwingUtilities.isDescendingFrom(c, this);
    }

    @Override
    public void add(JComponent comp, IOContainer.CallBacks cb) {
        if (callbacks.isEmpty()) {
            removeAll();
            add(tools, BorderLayout.WEST);
            add(tabs, BorderLayout.CENTER);
        }
        callbacks.put(comp, cb);
        tabs.addTab(comp.getName(), comp);
        revalidate();
        repaint();
    }

    /** Closes the tab; its owner is told, as NetBeans' Output window does. */
    @Override
    public void remove(JComponent comp) {
        IOContainer.CallBacks cb = callbacks.remove(comp);
        actions.remove(comp);
        tabs.remove(comp);
        if (callbacks.isEmpty()) {
            removeAll();
            add(empty);
            revalidate();
            repaint();
        }
        if (cb != null) {
            cb.closed();
        }
    }

    @Override
    public void select(JComponent comp) {
        if (callbacks.containsKey(comp)) {
            tabs.setSelectedComponent(comp);
        }
    }

    @Override
    public JComponent getSelected() {
        return (JComponent) tabs.getSelectedComponent();
    }

    @Override
    public void setTitle(JComponent comp, String name) {
        int i = tabs.indexOfComponent(comp);
        if (i >= 0) {
            tabs.setTitleAt(i, name);
        }
    }

    @Override
    public void setToolTipText(JComponent comp, String text) {
        int i = tabs.indexOfComponent(comp);
        if (i >= 0) {
            tabs.setToolTipTextAt(i, text);
        }
    }

    @Override
    public void setIcon(JComponent comp, Icon icon) {
        int i = tabs.indexOfComponent(comp);
        if (i >= 0) {
            tabs.setIconAt(i, icon);
        }
    }

    @Override
    public void setToolbarActions(JComponent comp, Action[] toolbarActions) {
        actions.put(comp, toolbarActions == null ? new Action[0] : toolbarActions);
        if (comp == shown) {
            updateTools();
        }
    }

    @Override
    public boolean isCloseable(JComponent comp) {
        return true;
    }

    /** Titles of the tabs (tests, E2E). */
    public java.util.List<String> titles() {
        java.util.List<String> l = new java.util.ArrayList<>();
        for (int i = 0; i < tabs.getTabCount(); i++) {
            l.add(String.valueOf(tabs.getTitleAt(i)).replaceAll("<[^>]*>", "").trim());
        }
        return l;
    }
}
