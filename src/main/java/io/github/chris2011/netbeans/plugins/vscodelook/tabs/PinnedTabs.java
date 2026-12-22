package io.github.chris2011.netbeans.plugins.vscodelook.tabs;

import io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Image;
import java.beans.PropertyChangeListener;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Icon;
import javax.swing.SwingUtilities;
import org.openide.filesystems.FileObject;
import org.openide.loaders.DataObject;
import org.openide.util.ImageUtilities;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/**
 * Pinned editor tabs, as in VS Code (SPEC.md 2z): they stand at the left with a pin before their icon, and Close, Close
 * All and Close Other leave them open. NetBeans' windows have a public property for that. Which files are pinned is an
 * attribute of the file, so they are pinned again after a restart. All on the EDT.
 */
public final class PinnedTabs {

    private static final String FILE_ATTRIBUTE = "vscodelook.pinned";
    /** Client property of a pinned tab: its icon without the pin. */
    private static final String ICON = "vscodelook.pinned.icon";
    /** Client property: the image with the pin. */
    private static final String WITH_PIN = "vscodelook.pinned.image";
    private static final int PIN = 12;
    private static final Color COLOR = new Color(0x3B8EEA);

    private static final PropertyChangeListener OPENED = e -> {
        if (TopComponent.Registry.PROP_TC_OPENED.equals(e.getPropertyName())) {
            SwingUtilities.invokeLater(() -> restore((TopComponent) e.getNewValue())); // it is in its place then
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
        TopComponent.getRegistry().removePropertyChangeListener(OPENED);
        TopComponent.getRegistry().addPropertyChangeListener(OPENED);
        new ArrayList<>(TopComponent.getRegistry().getOpened()).forEach(PinnedTabs::restore);
    }

    public static void uninstall() {
        TopComponent.getRegistry().removePropertyChangeListener(OPENED);
        new ArrayList<>(TopComponent.getRegistry().getOpened()).stream().filter(PinnedTabs::isPinned).forEach(PinnedTabs::release);
    }

    public static boolean isPinned(TopComponent tc) {
        return tc.getClientProperty(ICON) != null;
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
            tc.openAtTabPosition(pinnedBefore(tc)); // the first of those not pinned
        }
        tc.requestActive();
    }

    private static void restore(TopComponent tc) {
        FileObject f = tc != null && tc.isOpened() && !isPinned(tc) && canPin(tc) ? file(tc) : null;
        if (f != null && Boolean.TRUE.equals(f.getAttribute(FILE_ATTRIBUTE))) {
            pin(tc);
        }
    }

    private static void pin(TopComponent tc) {
        int at = pinnedBefore(tc);
        tc.putClientProperty(TopComponent.PROP_CLOSING_DISABLED, Boolean.TRUE);
        showPin(tc);
        tc.addPropertyChangeListener(ICONS);
        if (tc.getTabPosition() != at) {
            tc.openAtTabPosition(at); // NetBeans' option to sort the tabs has the last word
        }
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

    /** How many other pinned tabs are in the same group of tabs: they are the first ones. */
    private static int pinnedBefore(TopComponent tc) {
        org.openide.windows.Mode mode = WindowManager.getDefault().findMode(tc);
        int n = 0;
        for (TopComponent t : mode == null ? new TopComponent[0] : WindowManager.getDefault().getOpenedTopComponents(mode)) {
            if (t != tc && isPinned(t)) {
                n++;
            }
        }
        return n;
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
