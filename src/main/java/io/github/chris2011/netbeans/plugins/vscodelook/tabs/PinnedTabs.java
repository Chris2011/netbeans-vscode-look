package io.github.chris2011.netbeans.plugins.vscodelook.tabs;

import io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Image;
import java.beans.PropertyChangeListener;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.prefs.Preferences;
import javax.swing.Icon;
import javax.swing.SwingUtilities;
import org.openide.filesystems.FileObject;
import org.openide.loaders.DataObject;
import org.openide.util.ImageUtilities;
import org.openide.util.NbPreferences;
import org.openide.windows.Mode;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/**
 * Pinned editor tabs, as in VS Code (SPEC.md 2z): a group at the left ({@link PinnedArea}) with a pin before their icon, and Close, Close All
 * and Close Other leave them open. NetBeans' windows have a public property for that. Its option to sort the tabs holds in
 * the group and in the tabs after it, each by itself. Which files are pinned is an attribute of the file, so they are
 * pinned again after a restart. All on the EDT.
 */
public final class PinnedTabs {

    private static final String FILE_ATTRIBUTE = "vscodelook.pinned";
    /** Client property of a pinned tab: its icon without the pin. */
    private static final String ICON = "vscodelook.pinned.icon";
    /** Client property: the image with the pin. */
    private static final String WITH_PIN = "vscodelook.pinned.image";
    private static final int PIN = 12;
    private static final Color COLOR = new Color(0x3B8EEA);

    /** NetBeans' option Sort Document Tabs, in the preferences of its window system. */
    private static final String SORT = "editor.sort.tabs";
    private static final String UNSORTED = "None";

    /** NetBeans sorts all tabs, pinned or not, when one is opened, closed or moved. */
    private static final PropertyChangeListener TABS = e -> {
        if (TopComponent.Registry.PROP_TC_OPENED.equals(e.getPropertyName())) {
            SwingUtilities.invokeLater(() -> { // it is in its place then
                restore((TopComponent) e.getNewValue());
                arrange();
            });
        } else if (TopComponent.Registry.PROP_TC_CLOSED.equals(e.getPropertyName())
                || TopComponent.Registry.PROP_ACTIVATED.equals(e.getPropertyName())) {
            SwingUtilities.invokeLater(PinnedTabs::arrange);
        }
    };
    /** NetBeans sets the icon again, e.g. when the file changed. */
    private static final PropertyChangeListener ICONS = e -> {
        if ("icon".equals(e.getPropertyName())) {
            showPin((TopComponent) e.getSource());
        }
    };

    private PinnedTabs() {
    }

    public static void install() {
        TopComponent.getRegistry().removePropertyChangeListener(TABS);
        TopComponent.getRegistry().addPropertyChangeListener(TABS);
        new ArrayList<>(TopComponent.getRegistry().getOpened()).forEach(PinnedTabs::restore);
    }

    public static void uninstall() {
        TopComponent.getRegistry().removePropertyChangeListener(TABS);
        new ArrayList<>(TopComponent.getRegistry().getOpened()).stream().filter(PinnedTabs::isPinned).forEach(PinnedTabs::release);
        PinnedArea.uninstall();
    }

    public static boolean isPinned(TopComponent tc) {
        return tc != null && tc.getClientProperty(ICON) != null;
    }

    static boolean canPin(TopComponent tc) {
        return tc != null && WindowManager.getDefault().isOpenedEditorTopComponent(tc);
    }

    public static void set(TopComponent tc, boolean pinned) {
        if (pinned == isPinned(tc) || !canPin(tc)) {
            return;
        }
        FileObject f = file(tc);
        if (f != null) {
            try {
                f.setAttribute(FILE_ATTRIBUTE, pinned ? Boolean.TRUE : null);
            } catch (IOException ex) { // only until it is closed then
                java.util.logging.Logger.getLogger(PinnedTabs.class.getName()).log(java.util.logging.Level.INFO, null, ex);
            }
        }
        if (pinned) {
            pin(tc);
        } else {
            release(tc);
            arrange(WindowManager.getDefault().findMode(tc), true);
        }
        PinnedArea.update();
        tc.requestActive();
    }

    private static void restore(TopComponent tc) {
        FileObject f = tc != null && tc.isOpened() && !isPinned(tc) && canPin(tc) ? file(tc) : null;
        if (f != null && Boolean.TRUE.equals(f.getAttribute(FILE_ATTRIBUTE))) {
            pin(tc);
        }
    }

    private static void pin(TopComponent tc) {
        tc.putClientProperty(TopComponent.PROP_CLOSING_DISABLED, Boolean.TRUE);
        showPin(tc);
        tc.addPropertyChangeListener(ICONS);
        arrange(WindowManager.getDefault().findMode(tc), true);
        canClose(tc, false);
    }

    /** NetBeans asks for {@code PROP_CLOSING_DISABLED} only when another window gets active: until then its Close would work. */
    private static void canClose(TopComponent tc, boolean can) {
        javax.swing.Action close = org.openide.awt.Actions.forID("Window", "org.netbeans.core.windows.actions.CloseWindowAction");
        if (close != null && tc == TopComponent.getRegistry().getActivated()) {
            close.setEnabled(can);
        }
    }

    private static void release(TopComponent tc) {
        tc.removePropertyChangeListener(ICONS);
        Object icon = tc.getClientProperty(ICON);
        tc.putClientProperty(ICON, null);
        tc.putClientProperty(WITH_PIN, null);
        tc.putClientProperty(TopComponent.PROP_CLOSING_DISABLED, null);
        canClose(tc, true);
        tc.setIcon(icon instanceof Image ? (Image) icon : null);
    }

    /** The pinned tabs first again, wherever some are. */
    private static void arrange() {
        new ArrayList<>(TopComponent.getRegistry().getOpened()).stream().filter(PinnedTabs::isPinned)
                .map(WindowManager.getDefault()::findMode).distinct().forEach(m -> arrange(m, false));
        PinnedArea.update();
    }

    /**
     * The pinned tabs of a group of tabs first. {@code changed}: another tab is pinned than before, so NetBeans has to sort
     * once more. Its comparator is not public, but it sorts whenever a tab moves; and as it would undo the moves to the
     * front, its option is off while they are made.
     */
    private static void arrange(Mode mode, boolean changed) {
        if (mode == null || !changed && pinnedFirst(tabs(mode))) {
            return;
        }
        Preferences windows = NbPreferences.root().node("org/netbeans/core/windows");
        String sort = windows.get(SORT, null);
        List<TopComponent> tabs = tabs(mode);
        if (changed && tabs.size() > 1 && sort != null && !UNSORTED.equals(sort)) {
            tabs.get(0).openAtTabPosition(tabs.size() - 1);
        }
        windows.put(SORT, UNSORTED);
        try {
            int at = 0;
            for (TopComponent tc : tabs(mode)) {
                if (isPinned(tc)) {
                    tc.openAtTabPosition(at++);
                }
            }
        } finally {
            if (sort == null) {
                windows.remove(SORT);
            } else {
                windows.put(SORT, sort);
            }
        }
    }

    private static List<TopComponent> tabs(Mode mode) {
        return Arrays.asList(WindowManager.getDefault().getOpenedTopComponents(mode));
    }

    private static boolean pinnedFirst(List<TopComponent> tabs) {
        long pinned = tabs.stream().filter(PinnedTabs::isPinned).count();
        return tabs.stream().limit(pinned).allMatch(PinnedTabs::isPinned);
    }

    private static FileObject file(TopComponent tc) {
        DataObject d = tc.getLookup().lookup(DataObject.class);
        return d != null ? d.getPrimaryFile() : tc.getLookup().lookup(FileObject.class);
    }

    private static void showPin(TopComponent tc) {
        Image own = tc.getIcon();
        if (own != null && own == tc.getClientProperty(WITH_PIN)) {
            return;
        }
        tc.putClientProperty(ICON, own == null ? "" : own);
        Image pinned = ImageUtilities.icon2Image(new Pinned(own == null ? null : ImageUtilities.image2Icon(own)));
        tc.putClientProperty(WITH_PIN, pinned); // before: the change is told at once
        tc.setIcon(pinned);
    }

    /** The tab an action was called on: that of its context, else the editor in use. */
    static TopComponent tab(org.openide.util.Lookup context) {
        List<TopComponent> open = new ArrayList<>(TopComponent.getRegistry().getOpened());
        for (TopComponent tc : open) {
            if (tc.getLookup() == context) {
                return tc;
            }
        }
        TopComponent active = TopComponent.getRegistry().getActivated();
        if (canPin(active)) {
            return active;
        }
        javax.swing.text.JTextComponent editor = org.netbeans.api.editor.EditorRegistry.lastFocusedComponent();
        return editor == null ? null : (TopComponent) SwingUtilities.getAncestorOfClass(TopComponent.class, editor);
    }

    /** The pin before an icon. */
    private static final class Pinned implements Icon {
        private final Icon icon;
        private final Icon pin = ActivityIcons.get("pin", PIN);

        Pinned(Icon icon) {
            this.icon = icon;
        }

        @Override
        public void paintIcon(Component c, Graphics g0, int x, int y) {
            Graphics g = g0.create();
            g.setColor(COLOR);
            pin.paintIcon(c, g, x, y + (getIconHeight() - pin.getIconHeight()) / 2);
            g.dispose();
            if (icon != null) {
                icon.paintIcon(c, g0, x + pin.getIconWidth() + 2, y + (getIconHeight() - icon.getIconHeight()) / 2);
            }
        }

        @Override
        public int getIconWidth() {
            return pin.getIconWidth() + (icon == null ? 0 : 2 + icon.getIconWidth());
        }

        @Override
        public int getIconHeight() {
            return Math.max(pin.getIconHeight(), icon == null ? 0 : icon.getIconHeight());
        }
    }
}
