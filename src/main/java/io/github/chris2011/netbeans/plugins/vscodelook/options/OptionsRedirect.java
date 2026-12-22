package io.github.chris2011.netbeans.plugins.vscodelook.options;

import io.github.chris2011.netbeans.plugins.vscodelook.plugins.PluginsRedirect;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dialog;
import java.awt.Frame;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;
import org.netbeans.api.options.OptionsDisplayer;
import org.openide.DialogDescriptor;
import org.openide.DialogDisplayer;
import org.openide.NotifyDescriptor;
import org.openide.util.Lookup;
import org.openide.util.lookup.ServiceProvider;

/**
 * Links and buttons all over NetBeans open the options with {@link OptionsDisplayer}, which has no extension point but
 * shows its dialog with the {@link DialogDisplayer} service. This one comes first in the lookup, hands every dialog on
 * to NetBeans' own displayer, and for the options makes our dialog ({@link OptionsWindow}) instead (SPEC.md 2e.3b).
 * <p>
 * The classic panel still gets told the wanted page (after the dialog was made, before it is shown); our dialog follows
 * it by what the panel then shows: the visible category and its selected tab. If NetBeans changes that panel, our
 * dialog opens at its first page, or the classic dialog comes back. The plugin manager goes the same way
 * ({@link PluginsRedirect}).
 */
@ServiceProvider(service = DialogDisplayer.class, position = 1)
public final class OptionsRedirect extends DialogDisplayer {

    /** Content of the classic dialog; its class is not public. */
    private static final String CLASSIC = "org.netbeans.modules.options.OptionsPanel";
    private static boolean classicNext;

    /** The dialog made last and its window (E2E). */
    public static OptionsWindow last;
    public static Dialog lastDialog;

    /** NetBeans' own options dialog (button "Classic Options"). */
    static void openClassic(String path) {
        classicNext = true;
        if (path == null) {
            OptionsDisplayer.getDefault().open();
        } else { // it knows only categories and their pages
            String[] names = path.split("/");
            OptionsDisplayer.getDefault().open(names.length < 3 ? path : names[0] + "/" + names[1]);
        }
    }

    /** The displayer behind this one in the lookup: NetBeans' own. */
    private static DialogDisplayer next() {
        for (DialogDisplayer d : Lookup.getDefault().lookupAll(DialogDisplayer.class)) {
            if (!(d instanceof OptionsRedirect)) {
                return d;
            }
        }
        throw new IllegalStateException("No other DialogDisplayer");
    }

    @Override
    public Object notify(NotifyDescriptor descriptor) {
        return next().notify(descriptor);
    }

    @Override
    public void notifyLater(NotifyDescriptor descriptor) {
        next().notifyLater(descriptor);
    }

    @Override
    public <T extends NotifyDescriptor> java.util.concurrent.CompletableFuture<T> notifyFuture(T descriptor) {
        return next().notifyFuture(descriptor);
    }

    @Override
    public Dialog createDialog(DialogDescriptor descriptor) {
        Dialog ours = ours(descriptor);
        return ours != null ? ours : next().createDialog(descriptor);
    }

    @Override
    public Dialog createDialog(DialogDescriptor descriptor, Frame parent) {
        Dialog ours = ours(descriptor);
        return ours != null ? ours : next().createDialog(descriptor, parent);
    }

    private static Dialog ours(DialogDescriptor descriptor) {
        Dialog plugins = PluginsRedirect.dialog(descriptor);
        return plugins != null ? plugins : options(descriptor);
    }

    /** Our dialog when {@code descriptor} is the classic options, else null. */
    private static Dialog options(DialogDescriptor descriptor) {
        Object content = descriptor.getMessage();
        if (!(content instanceof JComponent) || !CLASSIC.equals(content.getClass().getName())) {
            return null;
        }
        if (classicNext) {
            classicNext = false;
            return null;
        }
        JComponent classic = (JComponent) content;
        OptionsWindow window = new OptionsWindow();
        Dialog dialog = window.createDialog(descriptor.isModal());
        // the panel tells every change of its category, just before it selects the tab: look after that
        PropertyChangeListener follow = e -> {
            if (String.valueOf(e.getPropertyName()).endsWith("helpCtx")) {
                SwingUtilities.invokeLater(() -> {
                    String path = path(classic, window.categories());
                    if (path != null) {
                        window.select(path);
                    }
                });
            }
        };
        classic.addPropertyChangeListener(follow);
        dialog.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
                classic.removePropertyChangeListener(follow);
                last = null;
                lastDialog = null;
            }
        });
        last = window;
        lastDialog = dialog;
        return dialog;
    }

    /**
     * The page the classic panel shows, as a path ("Editor/Formatting"): a tabbed category by its tab titles, another
     * one by the highlighted category label (the only one that looks different from the rest). Null: not found.
     */
    static String path(Container classic, List<AllOptions.Page> categories) {
        JTabbedPane tabs = shownTabs(classic);
        AllOptions.Page category = tabs == null ? null : owner(tabs, categories);
        if (category != null) {
            String tab = tabs.getTitleAt(tabs.getSelectedIndex());
            return category.pages.stream().filter(p -> p.title.equals(tab)).findFirst().map(p -> p.path).orElse(category.path);
        }
        List<JLabel> labels = new ArrayList<>();
        collect(classic, labels, categories);
        for (JLabel l : labels) {
            long alike = labels.stream().filter(o -> Objects.equals(o.getBackground(), l.getBackground())
                    && border(o) == border(l)).count();
            if (alike == 1 && labels.size() > 2) {
                return categories.stream().filter(c -> c.title.equals(l.getText())).findFirst().map(c -> c.path).orElse(null);
            }
        }
        return null;
    }

    /** Every label has a border object of its own: the selected one another kind (a line). */
    private static Class<?> border(JLabel l) {
        return l.getBorder() == null ? null : l.getBorder().getClass();
    }

    /** The category whose pages the tabs are, or null (Fonts & Colors has tabs of its own, one named like an editor page). */
    private static AllOptions.Page owner(JTabbedPane tabs, List<AllOptions.Page> categories) {
        AllOptions.Page best = null;
        int most = tabs.getTabCount() / 2; // more than half
        for (AllOptions.Page c : categories) {
            int n = 0;
            for (int i = 0; i < tabs.getTabCount(); i++) {
                String title = tabs.getTitleAt(i);
                n += c.pages.stream().anyMatch(p -> p.title.equals(title)) ? 1 : 0;
            }
            if (n > most) {
                most = n;
                best = c;
            }
        }
        return best;
    }

    /** The outermost tabbed pane of the visible category. */
    private static JTabbedPane shownTabs(Container c) {
        for (Component child : c.getComponents()) {
            if (!child.isVisible()) {
                continue; // other categories: cards that are not shown
            }
            if (child instanceof JTabbedPane && ((JTabbedPane) child).getSelectedIndex() >= 0) {
                return (JTabbedPane) child;
            }
            JTabbedPane t = child instanceof Container ? shownTabs((Container) child) : null;
            if (t != null) {
                return t;
            }
        }
        return null;
    }

    private static void collect(Container c, List<JLabel> labels, List<AllOptions.Page> categories) {
        for (Component child : c.getComponents()) {
            if (child instanceof JLabel && ((JLabel) child).getIcon() != null
                    && categories.stream().anyMatch(p -> p.title.equals(((JLabel) child).getText()))) {
                labels.add((JLabel) child);
            } else if (child instanceof Container) {
                collect((Container) child, labels, categories);
            }
        }
    }
}
