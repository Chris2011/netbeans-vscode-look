package io.github.chris2011.netbeans.plugins.vscodelook.titlebar;

import java.awt.Frame;
import javax.swing.JFrame;
import javax.swing.JRootPane;
import org.openide.windows.WindowManager;

/**
 * No title text in the title bar: the search box in the middle names the IDE ("Apache NetBeans IDE 31 – Search").
 * The window title itself stays NetBeans' own (task bar, Alt+Tab); FlatLaf only stops drawing it in the title bar
 * ({@code JRootPane.titleBarShowTitle}). Uninstalling shows it again.
 */
public final class WindowTitle {

    static final String SHOW_TITLE = "JRootPane.titleBarShowTitle";

    private WindowTitle() {
    }

    public static void install() {
        JRootPane root = root();
        if (root != null) {
            root.putClientProperty(SHOW_TITLE, false);
        }
    }

    public static void uninstall() {
        JRootPane root = root();
        if (root != null) {
            root.putClientProperty(SHOW_TITLE, null);
        }
    }

    /** True while the title bar shows no title (E2E). */
    public static boolean isHidden() {
        JRootPane root = root();
        return root != null && Boolean.FALSE.equals(root.getClientProperty(SHOW_TITLE));
    }

    /** "Apache NetBeans IDE 31": NetBeans' product name with version, from the window title. */
    public static String productName() {
        Frame frame = WindowManager.getDefault().getMainWindow();
        return productName(frame == null ? null : frame.getTitle());
    }

    /** The part of the title that names NetBeans: the project comes before or after it, depending on the version. */
    public static String productName(String title) {
        if (title == null || title.isBlank()) {
            return "Apache NetBeans";
        }
        for (String part : title.split(" - ")) {
            if (part.contains("Apache NetBeans")) {
                return part.trim();
            }
        }
        int dash = title.indexOf(" - ");
        return (dash > 0 ? title.substring(0, dash) : title).trim();
    }

    private static JRootPane root() {
        Frame frame = WindowManager.getDefault().getMainWindow();
        return frame instanceof JFrame ? ((JFrame) frame).getRootPane() : null;
    }
}
