package io.github.chris2011.netbeans.plugins.vscodelook.panel;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import javax.swing.Action;
import javax.swing.Icon;
import javax.swing.JComponent;
import org.openide.util.Lookup;
import org.openide.util.lookup.ServiceProvider;
import org.openide.windows.IOContainer;

/**
 * Output goes to the window it is used in. NetBeans asks for the place of all output tabs with the {@link
 * IOContainer.Provider} service; this one comes first in the lookup. A tab made or selected while a project window is
 * the active one goes to that window's {@link OutputView}, everything else to NetBeans' Output window. Tabs of a
 * project window that closes move to the main window; they keep running.
 */
@ServiceProvider(service = IOContainer.Provider.class, position = 1)
public final class OutputRouter implements IOContainer.Provider {

    /** The output of the project window the user is in; null in the main window. Set by the project windows. */
    public static volatile Supplier<OutputView> active = () -> null;

    /** One tab: where it is, and what the next place has to be told. The container calls back here. */
    private static final class Tab implements IOContainer.CallBacks {
        final JComponent comp;
        final IOContainer.CallBacks owner;
        /** null: NetBeans' Output window. */
        OutputView in;
        boolean moving;
        String title;
        String tip;
        Icon icon;
        Action[] actions;

        Tab(JComponent comp, IOContainer.CallBacks owner) {
            this.comp = comp;
            this.owner = owner;
        }

        @Override
        public void closed() {
            if (!moving) { // a move takes the tab out of one container, which is not the end of the output
                TABS.remove(comp);
                if (owner != null) {
                    owner.closed();
                }
            }
        }

        @Override
        public void selected() {
            if (owner != null) {
                owner.selected();
            }
        }

        @Override
        public void activated() {
            if (owner != null) {
                owner.activated();
            }
        }

        @Override
        public void deactivated() {
            if (owner != null) {
                owner.deactivated();
            }
        }

        void move(OutputView to) {
            moving = true;
            try {
                place(in).remove(comp);
            } finally {
                moving = false;
            }
            in = to;
            IOContainer.Provider p = place(to);
            p.add(comp, this);
            if (title != null) {
                p.setTitle(comp, title);
            }
            if (tip != null) {
                p.setToolTipText(comp, tip);
            }
            if (icon != null) {
                p.setIcon(comp, icon);
            }
            if (actions != null) {
                p.setToolbarActions(comp, actions);
            }
        }
    }

    private static final Map<JComponent, Tab> TABS = new WeakHashMap<>();
    /** NetBeans' Output window; replaced by tests. */
    static IOContainer.Provider main;

    private static IOContainer.Provider place(OutputView view) {
        if (view != null) {
            return view;
        }
        if (main == null) {
            for (IOContainer.Provider p : Lookup.getDefault().lookupAll(IOContainer.Provider.class)) {
                if (!(p instanceof OutputRouter)) {
                    main = p;
                    break;
                }
            }
        }
        return main;
    }

    /** Where a tab is now. */
    private static IOContainer.Provider of(JComponent comp) {
        Tab t = TABS.get(comp);
        return place(t == null ? null : t.in);
    }

    /** The project window with this view closes: its tabs go to the main window. Call on the EDT. */
    public static void release(OutputView view) {
        List<Tab> tabs = new ArrayList<>(TABS.values());
        tabs.stream().filter(t -> t.in == view).forEach(t -> t.move(null));
    }

    @Override
    public void open() {
        place(active.get()).open();
    }

    @Override
    public void requestActive() {
        place(active.get()).requestActive();
    }

    @Override
    public void requestVisible() {
        place(active.get()).requestVisible();
    }

    @Override
    public boolean isActivated() {
        return place(active.get()).isActivated();
    }

    @Override
    public JComponent getSelected() {
        return place(active.get()).getSelected();
    }

    @Override
    public void add(JComponent comp, IOContainer.CallBacks cb) {
        Tab t = new Tab(comp, cb);
        t.in = active.get();
        TABS.put(comp, t);
        place(t.in).add(comp, t);
    }

    @Override
    public void remove(JComponent comp) {
        of(comp).remove(comp);
    }

    /** A run started in a project window may reuse a tab from before the window existed: it comes along. */
    @Override
    public void select(JComponent comp) {
        Tab t = TABS.get(comp);
        OutputView now = active.get();
        if (t != null && t.in == null && now != null) {
            t.move(now);
        }
        of(comp).select(comp);
    }

    @Override
    public void setTitle(JComponent comp, String name) {
        Tab t = TABS.get(comp);
        if (t != null) {
            t.title = name;
        }
        of(comp).setTitle(comp, name);
    }

    @Override
    public void setToolTipText(JComponent comp, String text) {
        Tab t = TABS.get(comp);
        if (t != null) {
            t.tip = text;
        }
        of(comp).setToolTipText(comp, text);
    }

    @Override
    public void setIcon(JComponent comp, Icon icon) {
        Tab t = TABS.get(comp);
        if (t != null) {
            t.icon = icon;
        }
        of(comp).setIcon(comp, icon);
    }

    @Override
    public void setToolbarActions(JComponent comp, Action[] toolbarActions) {
        Tab t = TABS.get(comp);
        if (t != null) {
            t.actions = toolbarActions;
        }
        of(comp).setToolbarActions(comp, toolbarActions);
    }

    @Override
    public boolean isCloseable(JComponent comp) {
        return of(comp).isCloseable(comp);
    }
}
