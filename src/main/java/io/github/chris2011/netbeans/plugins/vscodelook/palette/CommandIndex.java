package io.github.chris2011.netbeans.plugins.vscodelook.palette;

import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.Action;
import javax.swing.KeyStroke;
import org.openide.awt.Actions;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.util.Utilities;

/**
 * Every action and every options panel of the IDE, read from the system file system (SPEC.md 2b):
 * names come from layer attributes, so most actions are not instantiated; menu path and shortcut are looked up
 * from Menu/ and Shortcuts/ + Keymaps/.
 */
public final class CommandIndex {

    /** An action: config path, display name, category ("Edit"), menu path, shortcut, search text. */
    public static final class Command {
        public final String path;
        public final String name;
        final String category;
        public final String menu;
        public final String shortcut;
        public final String lower;
        /** Icon resource from the layer (iconBase), may be null. */
        public String iconBase;

        Command(String path, String name, String category, String menu, String shortcut) {
            this.path = path;
            this.name = name;
            this.category = category;
            this.menu = menu;
            this.shortcut = shortcut;
            this.lower = (category + ": " + name).toLowerCase(Locale.ROOT);
        }

        public String label() {
            return category + ": " + name;
        }
    }

    /** An options panel: the path for OptionsDisplayer.open, its title and keywords. */
    public static final class Option {
        public final String path;
        final String title;
        public final String keywords;
        public final String lower;
        /** Icon of the options category, may be null. */
        public String iconBase;

        Option(String path, String title, String keywords) {
            this.path = path;
            this.title = title;
            this.keywords = keywords == null ? "" : keywords;
            this.lower = ("preferences: " + title).toLowerCase(Locale.ROOT);
        }

        public String label() {
            return "Preferences: " + title;
        }
    }

    /** Layer names of the actions of NetBeans' image viewer. */
    private static final String IMAGE_VIEWER = "org-netbeans-modules-image-";

    public static volatile List<Command> commands;
    public static volatile List<Option> options;

    private CommandIndex() {
    }

    /** Built once; a search that asks while the warm-up builds it waits for that instead of building it again. */
    public static List<Command> commands() {
        List<Command> c = commands;
        if (c == null) {
            synchronized (CommandIndex.class) {
                c = commands;
                if (c == null) {
                    c = commands = readCommands(FileUtil.getConfigRoot(), true);
                }
            }
        }
        return c;
    }

    public static List<Option> options() {
        List<Option> o = options;
        if (o == null) {
            synchronized (Option.class) {
                o = options;
                if (o == null) {
                    o = options = readOptions(FileUtil.getConfigRoot());
                }
            }
        }
        return o;
    }

    /** Builds both indexes now (call in the background after the UI is ready, so the first palette use is fast). */
    public static void warmUp() {
        commands();
        options();
    }

    /**
     * Reads Actions/**. {@code instantiate}: actions without a displayName attribute are created to ask their name
     * (false in tests, where they cannot be).
     */
    static List<Command> readCommands(FileObject config, boolean instantiate) {
        Map<String, String> menus = new HashMap<>();
        FileObject menu = config.getFileObject("Menu");
        if (menu != null) {
            collectMenus(menu, "", menus);
        }
        Map<String, String> keys = new HashMap<>();
        for (String folder : new String[] {"Shortcuts", "Keymaps/NetBeans"}) { // keymap profile wins over defaults
            FileObject f = config.getFileObject(folder);
            if (f != null) {
                for (FileObject s : f.getChildren()) {
                    Object original = s.getAttribute("originalFile");
                    if (original instanceof String) {
                        keys.put((String) original, keyText(s.getName()));
                    }
                }
            }
        }
        List<Command> list = new ArrayList<>();
        FileObject actions = config.getFileObject("Actions");
        if (actions != null) {
            collectActions(actions, menus, keys, instantiate, list);
        }
        return list;
    }

    private static void collectMenus(FileObject folder, String prefix, Map<String, String> out) {
        for (FileObject child : folder.getChildren()) {
            if (child.isFolder()) {
                String title = cleanName(displayName(child));
                collectMenus(child, prefix.isEmpty() ? title : prefix + " › " + title, out);
            } else {
                Object original = child.getAttribute("originalFile");
                if (original instanceof String && !prefix.isEmpty()) {
                    out.putIfAbsent((String) original, prefix);
                }
            }
        }
    }

    private static void collectActions(FileObject folder, Map<String, String> menus, Map<String, String> keys,
            boolean instantiate, List<Command> out) {
        for (FileObject child : folder.getChildren()) {
            if (child.isFolder()) {
                collectActions(child, menus, keys, instantiate, out);
                continue;
            }
            if (!"instance".equals(child.getExt())) {
                continue;
            }
            String name = null;
            Object attr = child.getAttribute("displayName");
            if (attr instanceof String) {
                name = (String) attr;
            } else if (instantiate) {
                try {
                    Action a = FileUtil.getConfigObject(child.getPath(), Action.class);
                    Object n = a == null ? null : a.getValue(Action.NAME);
                    name = n instanceof String ? (String) n : null;
                } catch (Throwable t) {
                    // an action that cannot be created here is not offered
                }
            }
            name = name == null ? null : cleanName(name);
            if (name == null || name.isEmpty()) {
                continue;
            }
            String category = folder.getNameExt();
            String where = menus.getOrDefault(child.getPath(), "");
            if (where.isEmpty() && child.getName().startsWith(IMAGE_VIEWER)) {
                where = "Image Viewer"; // NetBeans' zoom of an open image, also in View: says what it zooms
            }
            Command c = new Command(child.getPath(), name, category, where,
                    keys.getOrDefault(child.getPath(), ""));
            c.iconBase = attr(child, "iconBase", null);
            out.add(c);
        }
    }

    /** Reads OptionsDialog/**: top level categories and the panels inside them. */
    static List<Option> readOptions(FileObject config) {
        List<Option> list = new ArrayList<>();
        FileObject root = config.getFileObject("OptionsDialog");
        if (root == null) {
            return list;
        }
        for (FileObject cat : root.getChildren()) {
            if (!"instance".equals(cat.getExt())) {
                continue;
            }
            String catTitle = attr(cat, "categoryName", attr(cat, "displayName", cat.getName()));
            String catId = cat.getName();
            String icon = attr(cat, "iconBase", null);
            Option category = new Option(catId, cleanName(catTitle), attr(cat, "keywords", ""));
            category.iconBase = icon;
            list.add(category);
            FileObject sub = root.getFileObject(catId);
            if (sub != null && sub.isFolder()) {
                for (FileObject panel : sub.getChildren()) {
                    if (!"instance".equals(panel.getExt())) {
                        continue;
                    }
                    String title = attr(panel, "displayName", null);
                    if (title != null) {
                        Option o = new Option(catId + "/" + panel.getName(), cleanName(catTitle) + " › " + cleanName(title),
                                attr(panel, "keywords", ""));
                        o.iconBase = icon;
                        list.add(o);
                    }
                }
            }
        }
        return list;
    }

    private static String attr(FileObject fo, String name, String fallback) {
        Object v = fo.getAttribute(name);
        return v instanceof String && !((String) v).isEmpty() ? (String) v : fallback;
    }

    private static String displayName(FileObject folder) {
        Object v = folder.getAttribute("displayName");
        return v instanceof String ? (String) v : folder.getName();
    }

    /** Drops mnemonics ("&File" -> "File") and HTML. */
    static String cleanName(String name) {
        String n = Actions.cutAmpersand(name).replaceAll("<[^>]*>", "").trim();
        return n.endsWith("...") ? n.substring(0, n.length() - 3) + "…" : n;
    }

    /** "DS-O" -> "Ctrl+Shift+O" (D is the platform's main modifier). */
    static String keyText(String nbKey) {
        String first = nbKey.split(" ")[0]; // multi-key chords: show the first stroke
        KeyStroke ks = Utilities.stringToKey(first);
        if (ks == null) {
            return nbKey;
        }
        String mods = KeyEvent.getModifiersExText(ks.getModifiers());
        String key = KeyEvent.getKeyText(ks.getKeyCode());
        return mods.isEmpty() ? key : mods + "+" + key;
    }
}
