package io.github.chris2011.netbeans.plugins.vscodelook.theme;

import io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.prefs.Preferences;
import org.openide.LifecycleManager;
import org.openide.awt.NotificationDisplayer;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.util.NbPreferences;

/**
 * Copies the bundled theme (FlatLaf.properties and FlatLaf Dark editor colors) into the user's config,
 * once per {@link #VERSION}, and puts the user's own files back when the module is uninstalled or deactivated.
 * The first install keeps the user's files in {@code config/VSCodeLook/original/}; a file that did not exist
 * gets an {@code .absent} marker there instead, so restoring deletes it.
 * The look and feel is read at startup, so both directions show after a restart.
 */
public final class ThemeInstaller {

    /** Bump when a file under theme/ changes, so existing installs get it. */
    static final String VERSION = "15"; // 2: light theme and FlatLaf Light editor colors, 3: font 14, rounded panes, 4: no tab row line, 5: roomier menus, 6: terminal colors, 7: default scroll bar size, 8: no scroll bar styling, 9: scroll bar width against the font scaling, 10: smaller tree indent, 11: menus 1 px tighter, gray branch label, 12: light colors of VS Code Light 2026, 13: tree indent 2 px less, 14: tree indent 3 px less, 15: stronger diff colors

    private static final String EDITOR = "org-netbeans-modules-editor-settings-CustomFontsColors-";
    private static final String COLORING_TYPE = "nbeditor-settings-ColoringType";
    private static final String ORIGINAL = "VSCodeLook/original";
    private static final String ABSENT = ".absent";
    private static final Logger LOG = Logger.getLogger(ThemeInstaller.class.getName());

    /** Path below config/ and the editor coloring type the storage needs ({@code null} for non-editor files). */
    public static final String[][] FILES = files();

    /** FlatLaf.properties plus every editor color file for both profiles, FlatLaf Dark and FlatLaf Light. */
    private static String[][] files() {
        String[][] editor = {
            {"Editors/FontsColors/%s/" + EDITOR + "tokenColorings.xml", "token"},
            {"Editors/FontsColors/%s/" + EDITOR + "highlights.xml", "highlight"},
            {"Editors/text/x-java/FontsColors/%s/" + EDITOR + "tokenColorings.xml", "token"},
            {"Editors/text/javascript/FontsColors/%s/" + EDITOR + "tokenColorings.xml", "token"},
            {"Editors/text/x-php5/FontsColors/%s/" + EDITOR + "tokenColorings.xml", "token"},
        };
        java.util.List<String[]> all = new java.util.ArrayList<>();
        all.add(new String[] {"LookAndFeel/FlatLaf.properties", null});
        for (String profile : new String[] {"FlatLafDark", "FlatLafLight"}) {
            for (String[] e : editor) {
                all.add(new String[] {String.format(e[0], profile), e[1]});
            }
        }
        return all.toArray(new String[0][]);
    }

    private ThemeInstaller() {
    }

    /** Line of our FlatLaf.properties: tells our file from NetBeans' own or another tool's. */
    static final String MARKER = "Installed by the \"VS Code Look\" plugin";

    public static void installOnce() {
        Preferences prefs = NbPreferences.forModule(ThemeInstaller.class);
        // the version alone is not enough: NetBeans' FlatLaf options (or "Reset to FlatLaf ..." on the dashboard)
        // may have replaced the file meanwhile; then the IDE would start with plain FlatLaf
        if (VERSION.equals(prefs.get("themeVersion", null)) && installed(FileUtil.getConfigRoot())) {
            return;
        }
        try {
            install(FileUtil.getConfigRoot());
            prefs.put("themeVersion", VERSION);
            askForRestart("VS Code Look installed - restart NetBeans",
                    "Click to restart now. Your previous files are kept in config/" + ORIGINAL);
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "Could not install the VS Code theme", ex);
        }
    }

    /** Our FlatLaf.properties is in place. */
    static boolean installed(FileObject config) {
        FileObject f = config.getFileObject("LookAndFeel/FlatLaf.properties");
        try {
            return f != null && f.asText("UTF-8").contains(MARKER);
        } catch (IOException ex) {
            return false;
        }
    }

    /** Writes the theme files again (palette "Theme: Reinstall VS Code Look Theme"); applies after a restart. */
    public static void reinstall() {
        NbPreferences.forModule(ThemeInstaller.class).remove("themeVersion");
        installOnce();
    }

    public static void restoreOriginal() {
        try {
            restore(FileUtil.getConfigRoot());
            NbPreferences.forModule(ThemeInstaller.class).remove("themeVersion");
            askForRestart("VS Code Look removed - restart NetBeans", "Click to restart now with your previous look.");
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "Could not restore the previous theme", ex);
        }
    }

    /** Writes all theme files below {@code config}; saves each user file first, unless an earlier install did. */
    static void install(FileObject config) throws IOException {
        FileObject original = FileUtil.createFolder(config, ORIGINAL);
        for (String[] file : FILES) {
            String path = file[0];
            FileObject current = config.getFileObject(path);
            if (original.getFileObject(path) == null && original.getFileObject(path + ABSENT) == null) {
                if (current != null) {
                    FileUtil.copyFile(current, FileUtil.createFolder(original, folder(path)), current.getName());
                } else {
                    FileUtil.createData(original, path + ABSENT);
                }
            }
            FileObject target = current != null ? current : FileUtil.createData(config, path);
            try (InputStream in = ThemeInstaller.class.getResourceAsStream("/io/github/chris2011/netbeans/plugins/vscodelook/theme/" + path);
                 OutputStream out = target.getOutputStream()) {
                if (in == null) {
                    throw new IOException("Missing bundled theme file: " + path);
                }
                in.transferTo(out);
            }
            if (file[1] != null) {
                target.setAttribute(COLORING_TYPE, file[1]);
            }
        }
    }

    /** Puts the saved user files back, deletes theme files the user did not have, then drops the saved copies. */
    static void restore(FileObject config) throws IOException {
        FileObject original = config.getFileObject(ORIGINAL);
        if (original == null) {
            return;
        }
        for (String[] file : FILES) {
            String path = file[0];
            FileObject saved = original.getFileObject(path);
            boolean absent = original.getFileObject(path + ABSENT) != null;
            if (saved == null && !absent) {
                continue; // never installed
            }
            FileObject current = config.getFileObject(path);
            if (current != null && current.canWrite()) {
                current.delete();
            }
            if (saved != null) {
                FileUtil.copyFile(saved, FileUtil.createFolder(config, folder(path)), saved.getName());
            }
        }
        // the saved copies go; settings.json stays, as NetBeans keeps a module's preferences
        FileObject saved = config.getFileObject(ORIGINAL);
        if (saved != null) {
            saved.delete();
        }
        FileObject folder = config.getFileObject("VSCodeLook");
        if (folder != null && folder.getChildren().length == 0) {
            folder.delete();
        }
    }

    private static String folder(String path) {
        return path.substring(0, path.lastIndexOf('/'));
    }

    public static void askForRestart(String title, String details) {
        NotificationDisplayer.getDefault().notify(title, ActivityIcons.get("settings", 16), details, e -> restart());
    }

    public static void restart() {
        LifecycleManager.getDefault().markForRestart();
        LifecycleManager.getDefault().exit();
    }
}
