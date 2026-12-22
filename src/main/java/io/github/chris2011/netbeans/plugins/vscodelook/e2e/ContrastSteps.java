package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.LinkedHashSet;
import java.util.Set;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JTable;
import javax.swing.JTree;
import javax.swing.ListModel;
import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/**
 * After a switch between dark and light everything must be readable: text against what is behind it at least 4.5:1
 * (WCAG AA, 3:1 for large text), and no area may keep the colors of the theme before. With NetBeans' GUI builder, its
 * palette, Properties and Navigator open, as the user had them.
 */
public final class ContrastSteps extends E2ESupport {

    private static final double AA = 4.5;
    private static final double AA_LARGE = 3.0;

    public Boolean audit() throws Exception {
        String dirs = System.getProperty(E2EScenario.PROP + ".projects");
        File form = new File(new File(dirs.split(";")[1]).getParentFile(), "c/src/main/java/demo/FormProbe.java");
        org.openide.filesystems.FileObject fo = org.openide.filesystems.FileUtil.toFileObject(org.openide.filesystems.FileUtil.normalizeFile(form));
        onEdt(() -> {
            org.openide.loaders.DataObject.find(fo).getLookup().lookup(org.openide.cookies.OpenCookie.class).open();
            return null;
        });
        boolean palette = waitFor(() -> shownWindow("CommonPalette"));
        onEdt(() -> {
            TopComponent tc = WindowManager.getDefault().findTopComponent("properties");
            if (tc != null) {
                tc.open();
            }
            io.github.chris2011.netbeans.plugins.vscodelook.explorer.Reveal.section(
                    io.github.chris2011.netbeans.plugins.vscodelook.explorer.Reveal.NAVIGATOR);
            return null;
        });
        Thread.sleep(3000);
        StringBuilder report = new StringBuilder();
        int bad = audit("dark at the start", report);
        snapshot(WindowManager.getDefault().getMainWindow(), "contrast-dark-start.png");
        for (String state : new String[] {"light after the switch", "dark after the switch"}) {
            switchTheme();
            Thread.sleep(2500);
            bad += audit(state, report);
            snapshot(WindowManager.getDefault().getMainWindow(), "contrast-" + state.split(" ")[0] + ".png");
        }
        java.nio.file.Files.writeString(new File(new File(System.getProperty(E2EScenario.PROP)).getParentFile(), "contrast.txt").toPath(), report);
        onEdt(() -> {
            for (TopComponent tc : TopComponent.getRegistry().getOpened()) {
                if (tc.getLookup().lookup(org.openide.loaders.DataObject.class) != null
                        && fo.equals(tc.getLookup().lookup(org.openide.loaders.DataObject.class).getPrimaryFile())) {
                    tc.close();
                }
            }
            return null;
        });
        if (!palette || bad > 0) {
            throw new AssertionError((palette ? "" : "the palette did not open; ") + bad + " places below AA or in the old theme, see contrast.txt");
        }
        return true;
    }

    private static boolean shownWindow(String id) {
        TopComponent tc = WindowManager.getDefault().findTopComponent(id);
        return tc != null && tc.isShowing();
    }

    /** All places of one state; their number. */
    private static int audit(String state, StringBuilder report) throws Exception {
        Set<String> found = onEdt(() -> {
            Set<String> out = new LinkedHashSet<>();
            boolean dark = io.github.chris2011.netbeans.plugins.vscodelook.common.Colors.isDark();
            for (Window w : Window.getWindows()) {
                if (w.isShowing()) {
                    walk(w, w, out);
                }
            }
            for (TopComponent tc : TopComponent.getRegistry().getOpened()) {
                if (tc.isShowing() && tc.getWidth() > 40 && tc.getHeight() > 40) {
                    String area = oldArea(tc, dark);
                    if (area != null) {
                        out.add("old theme | " + tc.getName() + " (" + tc.getClass().getName() + ") | " + area);
                    }
                }
            }
            return out;
        });
        report.append("== ").append(state).append(": ").append(found.size()).append('\n');
        found.forEach(f -> report.append(f).append('\n'));
        return found.size();
    }

    private static void walk(Component c, Window w, Set<String> out) {
        if (!c.isShowing() || c.getWidth() <= 0 || c.getHeight() <= 0) {
            return;
        }
        if (c instanceof JList) {
            list((JList<?>) c, out);
        } else if (c instanceof JTree) {
            tree((JTree) c, out);
        } else if (c instanceof JTable) {
            table((JTable) c, out);
        } else if (c instanceof JComponent && !isEditor(c)) {
            String text = text((JComponent) c);
            if (text != null) {
                check(c, text, c.getForeground(), background(c), out);
            }
        }
        if (c instanceof Container && !(c instanceof JList) && !(c instanceof JTree) && !(c instanceof JTable)) {
            for (Component child : ((Container) c).getComponents()) {
                walk(child, w, out);
            }
        }
    }

    private static boolean isEditor(Component c) {
        return c instanceof JTextComponent && ((JTextComponent) c).getDocument().getProperty("mimeType") != null;
    }

    /** The text a component shows itself; null: none, or it does not count (disabled controls, WCAG). */
    private static String text(JComponent c) {
        String t = c instanceof JLabel ? ((JLabel) c).getText()
                : c instanceof AbstractButton ? ((AbstractButton) c).getText()
                : c instanceof JTextComponent ? ((JTextComponent) c).getText() : null;
        if (t == null || t.isBlank() || !c.isEnabled()) {
            return null;
        }
        return t.replaceAll("<[^>]*>", "").trim();
    }

    private static void list(JList<?> list, Set<String> out) {
        ListModel<?> m = list.getModel();
        @SuppressWarnings({"unchecked", "rawtypes"})
        javax.swing.ListCellRenderer<Object> r = (javax.swing.ListCellRenderer) list.getCellRenderer();
        for (int i = 0; i < Math.min(8, m.getSize()); i++) {
            Component cell = r.getListCellRendererComponent(list, m.getElementAt(i), i, false, false);
            cell(list, cell, out);
        }
    }

    private static void tree(JTree tree, Set<String> out) {
        for (int i = 0; i < Math.min(8, tree.getRowCount()); i++) {
            Object node = tree.getPathForRow(i).getLastPathComponent();
            Component cell = tree.getCellRenderer().getTreeCellRendererComponent(tree, node, false, tree.isExpanded(i),
                    tree.getModel().isLeaf(node), i, false);
            cell(tree, cell, out);
        }
    }

    private static void table(JTable table, Set<String> out) {
        for (int row = 0; row < Math.min(8, table.getRowCount()); row++) {
            for (int col = 0; col < Math.min(4, table.getColumnCount()); col++) {
                cell(table, table.prepareRenderer(table.getCellRenderer(row, col), row, col), out);
            }
        }
    }

    private static void cell(JComponent owner, Component cell, Set<String> out) {
        String text = cell instanceof JComponent ? text((JComponent) cell) : null;
        if (text != null) {
            Color bg = cell.isBackgroundSet() && ((JComponent) cell).isOpaque() ? cell.getBackground() : background(owner);
            check(owner, text + " (cell)", cell.getForeground(), bg, out);
        }
    }

    /** What is behind a component: its own color when it paints it, else that of the next one that does. */
    private static Color background(Component c) {
        for (Component p = c; p != null; p = p.getParent()) {
            boolean button = p instanceof javax.swing.JButton && ((javax.swing.JButton) p).isContentAreaFilled()
                    && ((JComponent) p).getClientProperty("FlatLaf.style") != null; // one in blue paints it itself, though not opaque
            if (p instanceof JComponent && (((JComponent) p).isOpaque() || button) && p.getBackground() != null
                    || !(p instanceof JComponent) && p.getBackground() != null) {
                return p.getBackground();
            }
        }
        return Color.GRAY;
    }

    private static void check(Component c, String text, Color fg, Color bg, Set<String> out) {
        if (fg == null || bg == null || fg.getAlpha() < 255) {
            return;
        }
        double ratio = contrast(fg, bg);
        java.awt.Font f = c.getFont();
        boolean large = f != null && (f.getSize2D() >= 24 || f.isBold() && f.getSize2D() >= 18.66f);
        if (ratio < (large ? AA_LARGE : AA)) {
            out.add(String.format("%.2f | %s | %s | '%s' | %s on %s", ratio, path(c), c.getClass().getName(),
                    text.length() > 40 ? text.substring(0, 40) : text, hex(fg), hex(bg)));
        }
    }

    /** A large part of a window in the colors of the other theme; null: none. */
    private static String oldArea(TopComponent tc, boolean dark) {
        BufferedImage img = new BufferedImage(tc.getWidth(), tc.getHeight(), BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = img.createGraphics();
        g.setColor(background(tc)); // what shows where it paints nothing
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        tc.paint(g);
        g.dispose();
        int other = 0;
        int all = 0;
        for (int y = 0; y < img.getHeight(); y += 4) {
            for (int x = 0; x < img.getWidth(); x += 4) {
                double l = luminance(new Color(img.getRGB(x, y)));
                all++;
                if (dark ? l > 0.45 : l < 0.05) {
                    other++;
                }
            }
        }
        return other > all * 0.35 ? (100 * other / all) + " % of it is " + (dark ? "light" : "dark") : null;
    }

    private static String path(Component c) {
        StringBuilder sb = new StringBuilder();
        for (Component p = c; p != null && !(p instanceof Window); p = p.getParent()) {
            if (p instanceof TopComponent) {
                sb.insert(0, "[" + ((TopComponent) p).getName() + "] ");
                break;
            }
        }
        Window w = SwingUtilities.getWindowAncestor(c);
        return (w instanceof java.awt.Dialog ? "dialog " + ((java.awt.Dialog) w).getTitle() + " " : w instanceof java.awt.Frame
                && w != WindowManager.getDefault().getMainWindow() ? "window " + ((java.awt.Frame) w).getTitle() + " " : "") + sb;
    }

    private static String hex(Color c) {
        return String.format("#%06X", c.getRGB() & 0xFFFFFF);
    }

    static double contrast(Color a, Color b) {
        double x = luminance(a);
        double y = luminance(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    static double luminance(Color c) {
        double[] rgb = {c.getRed() / 255.0, c.getGreen() / 255.0, c.getBlue() / 255.0};
        for (int i = 0; i < 3; i++) {
            rgb[i] = rgb[i] <= 0.03928 ? rgb[i] / 12.92 : Math.pow((rgb[i] + 0.055) / 1.055, 2.4);
        }
        return 0.2126 * rgb[0] + 0.7152 * rgb[1] + 0.0722 * rgb[2];
    }
}
