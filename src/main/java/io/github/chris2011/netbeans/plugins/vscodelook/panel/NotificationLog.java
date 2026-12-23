package io.github.chris2011.netbeans.plugins.vscodelook.panel;

import java.awt.event.ActionListener;
import java.util.Calendar;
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
 * exists once. Comes first in the lookup and hands each notification on to NetBeans' displayer, except for the exceptions
 * of a project window: only that window shows them.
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
        final Priority priority;
        final Category category;
        final Calendar created = Calendar.getInstance();
        /** The details when they are a component: NetBeans' own, shown here as a {@link DetailsCopy}. Or null. */
        private JComponent details;
        /** The component NetBeans would show in its balloon: shown in the toast. Or null. */
        private JComponent balloon;
        private volatile boolean read;
        private Notification original;
        /** The Notifications of the project window it is only for; null: it is for all windows. */
        private java.lang.ref.WeakReference<NotificationsView> only;

        Entry(String title, Icon icon, String text, ActionListener action, Priority priority, Category category) {
            this.title = title == null ? "" : title;
            this.icon = icon;
            this.text = text == null ? "" : text;
            this.action = action;
            this.priority = priority == null ? Priority.NORMAL : priority;
            this.category = category == null ? Category.INFO : category;
        }

        private Entry details(JComponent balloon, JComponent popup) {
            this.balloon = balloon;
            this.details = popup;
            return this;
        }

        /** The one view that shows it; null: all of them, or its window is gone. */
        NotificationsView only() {
            return only == null ? null : only.get();
        }

        boolean isFor(NotificationsView view) {
            return only == null || only.get() == view;
        }

        JComponent details() {
            return details;
        }

        JComponent balloon() {
            return balloon;
        }

        /** Seen in the Notifications of a window (shown in bold until then). */
        public boolean isRead() {
            return read;
        }

        public void markAsRead(boolean read) {
            if (this.read != read) {
                this.read = read;
                CHANGES.fireChange();
            }
        }

        @Override
        public void clear() {
            if (original != null) {
                original.clear();
            }
            if (ENTRIES.remove(this)) {
                CHANGES.fireChange();
            }
            Toasts.hideLater(this);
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

    /** The category of that name; Info when there is none. */
    private static Category category(String name) {
        for (Category c : Category.getCategories()) {
            if (c.getName().equals(name)) {
                return c;
            }
        }
        return Category.INFO;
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
        if (Toasts.enabled()) { // silent ones, too: NetBeans reports exceptions that way
            Toasts.later(e);
        }
        return e;
    }

    /** What NetBeans gets: silent while toasts show them, so its balloon does not show as well. */
    private static Priority forNetBeans(Priority p) {
        return Toasts.enabled() ? Priority.SILENT : p;
    }

    @Override
    public Notification notify(String title, Icon icon, String detailsText, ActionListener detailsAction, Priority priority) {
        NotificationDisplayer d = next();
        return add(new Entry(title, icon, detailsText, detailsAction, priority, null),
                d == null ? null : d.notify(title, icon, detailsText, detailsAction, forNetBeans(priority)));
    }

    @Override
    public Notification notify(String title, Icon icon, String detailsText, ActionListener detailsAction, Priority priority,
            Category category) {
        NotificationDisplayer d = next();
        return add(new Entry(title, icon, detailsText, detailsAction, priority, category),
                d == null ? null : d.notify(title, icon, detailsText, detailsAction, forNetBeans(priority), category));
    }

    @Override
    public Notification notify(String title, Icon icon, String detailsText, ActionListener detailsAction, Priority priority,
            String categoryName) {
        NotificationDisplayer d = next();
        return add(new Entry(title, icon, detailsText, detailsAction, priority, category(categoryName)),
                d == null ? null : d.notify(title, icon, detailsText, detailsAction, forNetBeans(priority), categoryName));
    }

    // with components for the details: they can be in one place only; the popup one is NetBeans' own (the windows show
    // copies), the balloon one is the toast's

    @Override
    public Notification notify(String title, Icon icon, JComponent balloonDetails, JComponent popupDetails, Priority priority) {
        NotificationDisplayer d = next();
        return add(new Entry(title, icon, null, null, priority, null).details(balloonDetails, popupDetails),
                d == null ? null : d.notify(title, icon, balloonDetails, popupDetails, forNetBeans(priority)));
    }

    @Override
    public Notification notify(String title, Icon icon, JComponent balloonDetails, JComponent popupDetails, Priority priority,
            Category category) {
        Entry e = new Entry(title, icon, null, null, priority, category).details(balloonDetails, popupDetails);
        NotificationsView own = priority == Priority.SILENT && category == Category.ERROR ? Toasts.activeView() : null;
        if (own != null) { // so NetBeans reports exceptions: it would show this one in the main window, too
            e.only = new java.lang.ref.WeakReference<>(own);
            return add(e, null);
        }
        NotificationDisplayer d = next();
        return add(e,
                d == null ? null : d.notify(title, icon, balloonDetails, popupDetails, forNetBeans(priority), category));
    }

    @Override
    public Notification notify(String title, Icon icon, JComponent balloonDetails, JComponent popupDetails, Priority priority,
            String categoryName) {
        NotificationDisplayer d = next();
        return add(new Entry(title, icon, null, null, priority, category(categoryName)).details(balloonDetails, popupDetails),
                d == null ? null : d.notify(title, icon, balloonDetails, popupDetails, forNetBeans(priority), categoryName));
    }
}
