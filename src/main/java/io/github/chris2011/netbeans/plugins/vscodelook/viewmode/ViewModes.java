package io.github.chris2011.netbeans.plugins.vscodelook.viewmode;

import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.awt.FontMetrics;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.beans.PropertyChangeListener;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeListener;
import javax.swing.text.JTextComponent;
import org.netbeans.api.editor.EditorRegistry;
import org.openide.awt.StatusDisplayer;
import org.openide.util.ChangeSupport;
import org.openide.windows.TopComponent;

/**
 * The viewing modes of every window ({@link ViewMode}), one at a time. Choosing the one that is on leaves it; what was
 * open before comes back. Only on the EDT.
 */
public final class ViewModes {

    /** Width of the text column in the distraction-free mode, in characters. */
    public static final String COLUMNS = "viewModes.columns";
    /** Size of the editor font in the presentation mode. */
    public static final String PRESENTATION_FONT = "viewModes.presentationFont";
    /** Points added to the font size of an editor: NetBeans' zoom (Alt + mouse wheel). */
    private static final String ZOOM = "text-zoom";

    private static final Map<Window, State> STATES = new WeakHashMap<>();
    private static final ChangeSupport CHANGES = new ChangeSupport(ViewModes.class);

    private static final class State {
        ViewMode mode;
        /** Editors shown larger, with their zoom before. */
        final Map<JTextComponent, Object> zoomed = new WeakHashMap<>();
        JComponent margins;
        ComponentAdapter resized;
        boolean switching;
    }

    private ViewModes() {
    }

    public static void addChangeListener(ChangeListener l) {
        CHANGES.addChangeListener(l);
    }

    public static void removeChangeListener(ChangeListener l) {
        CHANGES.removeChangeListener(l);
    }

    /** Something of a window's layout changed: buttons show it. */
    public static void fireChange() {
        CHANGES.fireChange();
    }

    /** The window the user is in. */
    public static ViewWindow active() {
        ViewWindow project = ProjectWindows.viewOf(KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow());
        return project != null ? project : MainWindowView.INSTANCE;
    }

    /** The mode a window is in, null: the normal one. */
    public static ViewMode current(ViewWindow w) {
        State s = STATES.get(w.window());
        if (s != null && s.mode != null) {
            return s.mode;
        }
        return w.isEditorOnly() ? ViewMode.EDITOR_ONLY : w.isFullScreen() ? ViewMode.FULL_SCREEN : null;
    }

    /** Enters the mode; from it, or with Editor Only or Full Screen from a mode that has it, back to normal. */
    public static void toggle(ViewWindow w, ViewMode mode) {
        set(w, next(current(w), mode));
    }

    static ViewMode next(ViewMode now, ViewMode chosen) {
        boolean leave = now != null && (now == chosen || chosen == ViewMode.EDITOR_ONLY && now.editor
                || chosen == ViewMode.FULL_SCREEN && now.full);
        return leave ? null : chosen;
    }

    public static void set(ViewWindow w, ViewMode next) {
        State s = STATES.computeIfAbsent(w.window(), k -> new State());
        if (s.switching) {
            return;
        }
        s.switching = true;
        s.mode = next;
        unzoom(s);
        boolean editor = next != null && next.editor;
        boolean full = next != null && next.full;
        if (!editor) {
            w.setEditorOnly(false);
        }
        if (w.isFullScreen() != full) {
            w.setFullScreen(full); // NetBeans makes the main window anew for it: the editor after that
        }
        later(3, () -> {
            s.switching = false;
            if (editor && !w.isEditorOnly() && !w.setEditorOnly(true)) {
                StatusDisplayer.getDefault().setStatusText("Open a file first: " + next.title + " shows only the editor");
                set(w, null);
                return;
            }
            adjust(w, s);
            CHANGES.fireChange();
        });
    }

    private static void later(int times, Runnable r) {
        SwingUtilities.invokeLater(times <= 1 ? r : () -> later(times - 1, r));
    }

    /** Margins and font for the editor shown now; again for each other editor and size of the window. */
    private static void adjust(ViewWindow w, State s) {
        if (s.margins != null) {
            s.margins.setBorder(null);
            s.margins = null;
        }
        if (s.resized == null) {
            s.resized = new ComponentAdapter() {
                @Override
                public void componentResized(ComponentEvent e) {
                    if (!s.switching) {
                        SwingUtilities.invokeLater(() -> adjust(w, s));
                    }
                }
            };
            w.window().addComponentListener(s.resized);
        }
        JTextComponent text = editor(w.window());
        if (s.mode == null || text == null) {
            return;
        }
        if (s.mode.large && !s.zoomed.containsKey(text)) {
            Object before = text.getClientProperty(ZOOM);
            s.zoomed.put(text, before == null ? 0 : before);
            text.putClientProperty(ZOOM, Math.max(0, Settings.prefs().getInt(PRESENTATION_FONT, 24) - text.getFont().getSize()));
        }
        JComponent holder = s.mode.centered && w.isEditorOnly() ? w.editorHolder() : null;
        if (holder != null) {
            FontMetrics fm = text.getFontMetrics(text.getFont());
            int margin = margin(holder.getWidth(), Settings.prefs().getInt(COLUMNS, 120) * fm.charWidth('m') + 90);
            holder.setBorder(BorderFactory.createMatteBorder(0, margin, 0, margin, text.getBackground()));
            s.margins = holder;
        }
    }

    /** Left and right of a column of {@code want} pixels; none where it takes the whole width. */
    static int margin(int width, int want) {
        return Math.max(0, (width - want) / 2);
    }

    /** The editor of a window the user was in last. */
    private static JTextComponent editor(Window w) {
        for (JTextComponent c : EditorRegistry.componentList()) {
            if (c.isShowing() && SwingUtilities.getWindowAncestor(c) == w) {
                return c;
            }
        }
        return null;
    }

    private static void unzoom(State s) {
        new HashMap<>(s.zoomed).forEach((c, before) -> c.putClientProperty(ZOOM, before));
        s.zoomed.clear();
    }

    /**
     * Another editor was opened or chosen. NetBeans leaves Show Only Editor itself when another window is used (the
     * terminal with Ctrl+`, ...): the rest of the mode goes, too.
     */
    private static final PropertyChangeListener ACTIVATED = e -> {
        if (TopComponent.Registry.PROP_ACTIVATED.equals(e.getPropertyName()) && !STATES.isEmpty()) {
            later(2, () -> {
                ViewWindow w = active();
                State s = STATES.get(w.window());
                if (s != null && s.mode != null && !s.switching) {
                    if (s.mode.editor && !w.isEditorOnly()) {
                        set(w, null);
                    } else {
                        adjust(w, s);
                    }
                }
            });
        }
    };

    public static void install() {
        TopComponent.getRegistry().removePropertyChangeListener(ACTIVATED);
        TopComponent.getRegistry().addPropertyChangeListener(ACTIVATED);
        MainWindowView.INSTANCE.install();
    }

    public static void uninstall() {
        TopComponent.getRegistry().removePropertyChangeListener(ACTIVATED);
        if (current(MainWindowView.INSTANCE) != null) {
            set(MainWindowView.INSTANCE, null);
        }
        MainWindowView.INSTANCE.uninstall();
    }

    /** E2E: mode, margin and zoom of the editor of a window. */
    public static String report(ViewWindow w) {
        State s = STATES.get(w.window());
        JTextComponent text = editor(w.window());
        return current(w) + " editorOnly=" + w.isEditorOnly() + " fullScreen=" + w.isFullScreen()
                + " margin=" + (s == null || s.margins == null ? 0 : s.margins.getInsets().left)
                + " zoom=" + (text == null ? null : text.getClientProperty(ZOOM));
    }
}
