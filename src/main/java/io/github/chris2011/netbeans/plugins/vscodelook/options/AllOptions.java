package io.github.chris2011.netbeans.plugins.vscodelook.options;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.Icon;
import org.netbeans.spi.options.AdvancedOption;
import org.netbeans.spi.options.OptionsCategory;
import org.netbeans.spi.options.OptionsPanelController;
import org.openide.cookies.InstanceCookie;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;

/**
 * All pages of NetBeans' options, read from the layer like NetBeans' own dialog does (public options SPI):
 * categories are the {@link OptionsCategory} files of {@code OptionsDialog/}, their pages the {@link AdvancedOption}
 * files of {@code OptionsDialog/<category>/} (Editor › Formatting, Appearance › VS Code Look, ...).
 */
public final class AllOptions {

    static final String FOLDER = "OptionsDialog";
    private static final Logger LOG = Logger.getLogger(AllOptions.class.getName());

    /** A category or one of its pages. The controller is created when the page is first shown. */
    public static final class Page {
        /** Path as OptionsDisplayer takes it: "Editor", "Editor/Formatting", "Appearance/VSCodeLook". */
        public final String path;
        public final String title;
        public final Icon icon;
        final String keywords;
        final Supplier<OptionsPanelController> factory;
        public final List<Page> pages = new ArrayList<>();
        OptionsPanelController controller;
        javax.swing.JComponent component;

        Page(String path, String title, Icon icon, String keywords, Supplier<OptionsPanelController> factory) {
            this.path = path;
            this.title = title == null ? path : org.openide.awt.Actions.cutAmpersand(title); // "&Editor": a mnemonic
            this.icon = icon;
            this.keywords = keywords;
            this.factory = factory;
        }

        /** The page shown for this one: itself, or the first of its pages. */
        Page first() {
            return pages.isEmpty() ? this : pages.get(0).first();
        }

        /** A controller of its own for this page. */
        public OptionsPanelController create() {
            return factory.get();
        }

        /** Title and keywords contain every word of {@code query}. */
        boolean matches(String query) {
            String text = (title + " " + keywords + " " + path).toLowerCase(Locale.ROOT);
            for (String w : query.toLowerCase(Locale.ROOT).trim().split("\\s+")) {
                if (!w.isEmpty() && !text.contains(w)) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public String toString() {
            return title;
        }
    }

    private AllOptions() {
    }

    /** Categories in layer order, each with its pages. */
    public static List<Page> load(FileObject config) {
        List<Page> categories = new ArrayList<>();
        FileObject root = config.getFileObject(FOLDER);
        if (root == null) {
            return categories;
        }
        for (FileObject fo : FileUtil.getOrder(Arrays.asList(root.getChildren()), false)) {
            if (fo.isFolder()) {
                continue;
            }
            OptionsCategory category = instance(fo, OptionsCategory.class);
            if (category == null) {
                continue;
            }
            Page page = new Page(fo.getName(), category.getCategoryName(), category.getIcon(), keywords(fo), category::create);
            FileObject sub = root.getFileObject(fo.getName());
            if (sub != null && sub.isFolder()) {
                for (FileObject so : FileUtil.getOrder(Arrays.asList(sub.getChildren()), false)) {
                    AdvancedOption option = so.isFolder() ? null : instance(so, AdvancedOption.class);
                    if (option != null) {
                        Page p = new Page(fo.getName() + "/" + so.getName(), option.getDisplayName(), null,
                                keywords(so), option::create);
                        if (VSCodeLookOptions.PATH.equals(p.path)) {
                            p.pages.addAll(VSCodeLookOptions.pages());
                        }
                        page.pages.add(p);
                    }
                }
            }
            categories.add(page);
        }
        return categories;
    }

    /** The page with this path (one with pages selects its first page). */
    public static Page find(List<Page> categories, String path) {
        for (Page c : categories) {
            Page p = c.path.equals(path) ? c.first() : find(c.pages, path);
            if (p != null) {
                return p;
            }
        }
        return null;
    }

    private static String keywords(FileObject fo) {
        Object k = fo.getAttribute("keywords");
        return k == null ? "" : k.toString();
    }

    private static <T> T instance(FileObject fo, Class<T> type) {
        try {
            InstanceCookie ic = DataObject.find(fo).getLookup().lookup(InstanceCookie.class);
            Object o = ic == null ? null : ic.instanceCreate();
            return type.isInstance(o) ? type.cast(o) : null;
        } catch (Exception | LinkageError ex) {
            LOG.log(Level.FINE, "Options entry not usable: " + fo.getPath(), ex);
            return null;
        }
    }
}
