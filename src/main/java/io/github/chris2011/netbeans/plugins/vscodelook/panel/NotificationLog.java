package io.github.chris2011.netbeans.plugins.vscodelook.panel;

import java.awt.event.ActionListener;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.event.ChangeListener;
import org.openide.awt.Notification;
import org.openide.awt.NotificationDisplayer;
import org.openide.util.ChangeSupport;
import org.openide.util.Lookup;
import org.openide.util.lookup.ServiceProvider;

/**
 * Every notification of the IDE since it started, for the Notifications of the project windows: NetBeans' own window
 * exists once. Comes first in the lookup and hands each notification on to NetBeans' displayer.
 */
@ServiceProvider(service = NotificationDisplayer.class, position = 1)
public final class NotificationLog extends NotificationDisplayer {

    private static final int MAX = 200;
    private static final List<Entry> ENTRIES = new CopyOnWriteArrayList<>();
    private static final ChangeSupport CHANGES = new ChangeSupport(NotificationLog.class);

    /** One notification; {@link #clear()} takes it away in all windows and in NetBeans' own. */
    public static final class Entry extends Notification {
        final String title;
        final Icon icon;
        final String text;
        final ActionListener action;
        final LocalTime time = LocalTime.now();
        private Notification original;

        Entry(String title, Icon icon, String text, ActionListener action) {
            this.title = title == null ? "" : title;
            this.icon = icon;
            this.text = text == null ? "" : text;
            this.action = action;
        }

        @Override
        public void clear() {
            if (original != null) {
                original.clear();
            }
            if (ENTRIES.remove(this)) {
                CHANGES.fireChange();
            }
        }
    }

    /** Newest first. */
    public static List<Entry> entries() {
        return List.copyOf(ENTRIES);
    }

    public static void addChangeListener(ChangeListener l) {
        CHANGES.addChangeListener(l);
    }

    public static void removeChangeListener(ChangeListener l) {
        CHANGES.removeChangeListener(l);
    }

    /** NetBeans' displayer behind this one; null when there is none (tests). */
    private static NotificationDisplayer next() {
        for (NotificationDisplayer d : Lookup.getDefault().lookupAll(NotificationDisplayer.class)) {
            if (!(d instanceof NotificationLog)) {
                return d;
            }
        }
        return null;
    }

    private static Entry add(Entry e, Notification original) {
        e.original = original;
        ENTRIES.add(0, e);
        while (ENTRIES.size() > MAX) {
            ENTRIES.remove(ENTRIES.size() - 1);
        }
        CHANGES.fireChange();
        return e;
    }

    @Override
    public Notification notify(String title, Icon icon, String detailsText, ActionListener detailsAction, Priority priority) {
        NotificationDisplayer d = next();
        return add(new Entry(title, icon, detailsText, detailsAction),
                d == null ? null : d.notify(title, icon, detailsText, detailsAction, priority));
    }

    @Override
    public Notification notify(String title, Icon icon, String detailsText, ActionListener detailsAction, Priority priority,
            Category category) {
        NotificationDisplayer d = next();
        return add(new Entry(title, icon, detailsText, detailsAction),
                d == null ? null : d.notify(title, icon, detailsText, detailsAction, priority, category));
    }

    @Override
    public Notification notify(String title, Icon icon, String detailsText, ActionListener detailsAction, Priority priority,
            String categoryName) {
        NotificationDisplayer d = next();
        return add(new Entry(title, icon, detailsText, detailsAction),
                d == null ? null : d.notify(title, icon, detailsText, detailsAction, priority, categoryName));
    }

    // with components for the details: they can be in one place only, NetBeans' own; here the title

    @Override
    public Notification notify(String title, Icon icon, JComponent balloonDetails, JComponent popupDetails, Priority priority) {
        NotificationDisplayer d = next();
        return add(new Entry(title, icon, null, null),
                d == null ? null : d.notify(title, icon, balloonDetails, popupDetails, priority));
    }

    @Override
    public Notification notify(String title, Icon icon, JComponent balloonDetails, JComponent popupDetails, Priority priority,
            Category category) {
        NotificationDisplayer d = next();
        return add(new Entry(title, icon, null, null),
                d == null ? null : d.notify(title, icon, balloonDetails, popupDetails, priority, category));
    }

    @Override
    public Notification notify(String title, Icon icon, JComponent balloonDetails, JComponent popupDetails, Priority priority,
            String categoryName) {
        NotificationDisplayer d = next();
        return add(new Entry(title, icon, null, null),
                d == null ? null : d.notify(title, icon, balloonDetails, popupDetails, priority, categoryName));
    }
}
