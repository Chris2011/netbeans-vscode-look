package io.github.chris2011.netbeans.plugins.vscodelook.palette;

import io.github.chris2011.netbeans.plugins.vscodelook.palette.providers.HelpProvider;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.providers.TextProvider;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.providers.LineProvider;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.providers.TerminalProvider;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.providers.ViewProvider;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.providers.OptionProvider;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.providers.CommandProvider;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.providers.FileProvider;
import io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalPanel;

import java.awt.Desktop;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.Action;
import org.openide.awt.StatusDisplayer;
import org.openide.cookies.EditCookie;
import org.openide.cookies.OpenCookie;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.util.ContextAwareAction;
import org.openide.util.Utilities;
import org.openide.windows.WindowManager;

/** The built-in palette providers (SPEC.md 2b) and the helpers their actions use. */
public final class PaletteProviders {

    private PaletteProviders() {
    }

    public static List<PaletteItem.Provider> all() {
        return List.of(new FileProvider(), new CommandProvider(), new OptionProvider(), new ViewProvider(), new TerminalProvider(), new JavaSymbols.Types(), new JavaSymbols.Members(), new LineProvider(),
                new TextProvider(), new HelpProvider());
    }

    // ---- shared actions ------------------------------------------------------------------------

    public static void openFile(File file) {
        FileObject fo = FileUtil.toFileObject(FileUtil.normalizeFile(file));
        try {
            DataObject dob = fo == null ? null : DataObject.find(fo);
            OpenCookie open = dob == null ? null : dob.getLookup().lookup(OpenCookie.class);
            if (open != null) {
                open.open();
                return;
            }
            EditCookie edit = dob == null ? null : dob.getLookup().lookup(EditCookie.class);
            if (edit != null) {
                edit.edit();
            }
        } catch (Exception ex) {
            StatusDisplayer.getDefault().setStatusText("Cannot open " + file);
        }
    }

    public static void copy(String text) {
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
        StatusDisplayer.getDefault().setStatusText("Copied: " + text);
    }

    public static void runAction(String path) {
        if (io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows.openOwnInActiveWindow(path)) {
            return; // a window opened from a project window: its own instance, there
        }
        Action a = FileUtil.getConfigObject(path, Action.class);
        if (a instanceof ContextAwareAction) {
            a = ((ContextAwareAction) a).createContextAwareInstance(Utilities.actionsGlobalContext());
        }
        if (a == null) {
            return;
        }
        if (!a.isEnabled()) {
            StatusDisplayer.getDefault().setStatusText("Not available here: " + CommandIndex.cleanName(String.valueOf(a.getValue(Action.NAME))));
            return;
        }
        a.actionPerformed(new ActionEvent(WindowManager.getDefault().getMainWindow(), ActionEvent.ACTION_PERFORMED, ""));
    }

    public static List<PaletteItem.Action> fileActions(File f, String path) {
        return List.of(new PaletteItem.Action("Open", () -> openFile(f)),
                new PaletteItem.Action("Open Containing Folder", () -> {
                    try {
                        Desktop.getDesktop().open(f.getParentFile());
                    } catch (Exception ex) {
                        StatusDisplayer.getDefault().setStatusText("Cannot open folder " + f.getParent());
                    }
                }),
                new PaletteItem.Action("Copy Path", () -> copy(f.getAbsolutePath())),
                new PaletteItem.Action("Open in Integrated Terminal", () -> TerminalPanel.openIn(f.getParentFile())),
                new PaletteItem.Action("Copy Relative Path", () -> copy(path)));
    }


    /** The icon NetBeans shows for this kind of file (its node icon), cached per extension. */
    public static javax.swing.Icon fileIcon(File f) {
        return io.github.chris2011.netbeans.plugins.vscodelook.common.FileIcons.of(f);
    }

    /** Icon of a layer resource path (iconBase), or null. */
    public static javax.swing.Icon resourceIcon(String iconBase) {
        return iconBase == null ? null : org.openide.util.ImageUtilities.loadImageIcon(iconBase, false);
    }

    // ---- providers -----------------------------------------------------------------------------

    /** Fuzzy filter for small, fixed lists. */
    public static List<PaletteItem> filter(List<PaletteItem> all, String query, int limit) {
        String q = query.toLowerCase(Locale.ROOT);
        Fuzzy.TopN<PaletteItem> top = new Fuzzy.TopN<>(limit);
        for (PaletteItem i : all) {
            top.offer(i, q.isEmpty() ? 0 : Fuzzy.score(q, i.label, i.label.toLowerCase(Locale.ROOT), null));
        }
        List<PaletteItem> items = new ArrayList<>();
        for (Fuzzy.Scored<PaletteItem> hit : top.result()) {
            PaletteItem i = hit.value;
            int[] pos = q.isEmpty() ? null : new int[q.length()];
            if (pos != null) {
                Fuzzy.score(q, i.label, i.label.toLowerCase(Locale.ROOT), pos);
            }
            PaletteItem copy = new PaletteItem(i.group, i.label, i.detail, i.hint, hit.score, pos, i.actions).icon(i.icon);
            copy.toggle = i.toggle;
            items.add(copy);
        }
        return items;
    }
}
