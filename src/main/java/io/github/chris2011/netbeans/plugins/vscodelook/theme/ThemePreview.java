package io.github.chris2011.netbeans.plugins.vscodelook.theme;

import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.ui.FlatUIUtils;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.accessibility.Accessible;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.SwingUtilities;
import javax.swing.UIDefaults;
import javax.swing.event.ListSelectionListener;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import javax.swing.plaf.basic.ComboPopup;

/** How the elements look with a theme before it is used: real components, painted into a picture with its values. */
public final class ThemePreview implements Icon {

    private static final int WIDTH = 520;
    private static final int HEIGHT = 250;

    private final Map<String, BufferedImage> pictures = new HashMap<>();
    private String id;

    private ThemePreview() {
    }

    /** {@code combo}, with a picture of the chosen theme below, or of the one under the mouse in its open list. */
    public static JComponent below(JComboBox<String> combo, List<String> ids) {
        ThemePreview preview = new ThemePreview();
        JLabel picture = new JLabel(preview);
        picture.setName("theme.preview");
        picture.getAccessibleContext().setAccessibleName("Preview of the theme");
        picture.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
        combo.addActionListener(e -> preview.show(ids, combo.getSelectedIndex(), picture));
        ListSelectionListener passing = e -> preview.show(ids, ((JList<?>) e.getSource()).getSelectedIndex(), picture);
        combo.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
                Accessible popup = combo.getUI().getAccessibleChild(combo, 0);
                if (popup instanceof ComboPopup) {
                    JList<?> list = ((ComboPopup) popup).getList();
                    list.removeListSelectionListener(passing); // the same list as last time
                    list.addListSelectionListener(passing);
                }
            }

            @Override
            public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
                preview.show(ids, combo.getSelectedIndex(), picture);
            }

            @Override
            public void popupMenuCanceled(PopupMenuEvent e) {
            }
        });
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        top.add(combo);
        JPanel both = new JPanel(new BorderLayout());
        both.add(top, BorderLayout.NORTH);
        both.add(picture, BorderLayout.CENTER);
        return both;
    }

    private void show(List<String> ids, int i, JLabel picture) {
        if (i >= 0 && i < ids.size()) {
            id = ids.get(i);
            picture.repaint();
        }
    }

    @Override
    public void paintIcon(Component c, Graphics g, int x, int y) {
        if (id == null) {
            return;
        }
        double scale = ((Graphics2D) g).getTransform().getScaleX();
        boolean dark = Colors.isDark();
        BufferedImage image = pictures.computeIfAbsent(id + " " + dark + " " + scale + " " + getIconWidth(), k -> {
            UIDefaults values = ColorThemes.defaults(id, dark);
            return values == null ? new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB) : paint(values, getIconWidth(), getIconHeight(), scale);
        });
        g.drawImage(image, x, y, getIconWidth(), getIconHeight(), null);
    }

    @Override
    public int getIconWidth() {
        return Zoom.scale(WIDTH);
    }

    @Override
    public int getIconHeight() {
        return Zoom.scale(HEIGHT);
    }

    /** The elements with the values of another look and feel; the one in use stays. Call on the EDT. */
    static BufferedImage paint(UIDefaults values, int width, int height, double scale) {
        BufferedImage image = new BufferedImage((int) Math.ceil(width * scale), (int) Math.ceil(height * scale), BufferedImage.TYPE_INT_RGB);
        boolean shared = FlatUIUtils.setUseSharedUIs(false); // those keep the colors they were made with
        try {
            FlatLaf.runWithUIDefaultsGetter(key -> value(values, key), () -> {
                ThemeSample sample = new ThemeSample(values);
                JRootPane root = new JRootPane();
                root.setContentPane(sample);
                root.setDefaultButton(sample.primary);
                sample.setSize(width, height);
                layout(sample);
                Graphics2D g = image.createGraphics();
                g.scale(scale, scale);
                sample.print(g); // not through the buffer of a window
                g.setColor(values.getColor("Component.borderColor"));
                g.drawRect(0, 0, width - 1, height - 1);
                g.dispose();
            });
        } finally {
            FlatUIUtils.setUseSharedUIs(shared);
        }
        return image;
    }

    /** Null: as in the look and feel in use, so its fonts; other threads see nothing of the preview. */
    private static Object value(UIDefaults values, Object key) {
        String name = String.valueOf(key);
        if (!SwingUtilities.isEventDispatchThread() || name.endsWith("ont")) { // font, defaultFont
            return null;
        }
        Object value = values.get(key);
        return value == null ? FlatLaf.NULL_VALUE : value;
    }

    private static void layout(Container c) {
        c.doLayout();
        for (Component child : c.getComponents()) {
            if (child instanceof Container) {
                layout((Container) child);
            }
        }
    }
}
