package io.github.chris2011.netbeans.plugins.vscodelook.project;

import io.github.chris2011.netbeans.plugins.vscodelook.theme.LookRefresh;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Image;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.border.TitledBorder;
import org.openide.awt.Actions;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.util.ImageUtilities;
import org.openide.util.Utilities;

/**
 * The editor area without a file, as the main window has it: NetBeans' logo and the actions to start with. Both come
 * from the layer folder NetBeans takes them from, so they are the same in every window, also when a plugin adds one.
 */
public final class EditorBackground extends JPanel {

    private static final String FOLDER = "Windows2/Background";
    /** The actions of the main window's empty editor. */
    public static final String ACTIONS = FOLDER + "/Actions";

    private final JPanel actions = new JPanel(new GridLayout(0, 1));

    EditorBackground() {
        super(new GridBagLayout());
        setOpaque(false);
        actions.setOpaque(false);
        GridBagConstraints apart = new GridBagConstraints();
        apart.ipadx = 50;
        FileObject folder = FileUtil.getConfigFile(FOLDER);
        Object name = folder == null ? null : folder.getAttribute("backgroundImage");
        Image image = name instanceof String ? ImageUtilities.loadImage((String) name) : null;
        if (image != null) {
            JLabel logo = new JLabel(ImageUtilities.image2Icon(image));
            logo.setMinimumSize(new Dimension(0, 0));
            add(logo, apart);
        }
        for (Action a : Utilities.actionsForPath(ACTIONS)) {
            if (a != null) { // a separator
                actions.add(new ActionButton(a));
            }
        }
        add(actions, apart);
    }

    /** Names of the actions (tests, E2E). */
    public List<String> texts() {
        List<String> out = new ArrayList<>();
        for (java.awt.Component c : actions.getComponents()) {
            out.add(((JButton) c).getText());
        }
        return out;
    }

    /** The name of an action with its shortcut below. */
    private static final class ActionButton extends JButton {

        private final TitledBorder shortcut = new TitledBorder(BorderFactory.createEmptyBorder(2, 20, 2, 40), "",
                TitledBorder.LEFT, TitledBorder.ABOVE_BOTTOM);

        ActionButton(Action a) {
            setContentAreaFilled(false);
            setRolloverEnabled(true);
            setHorizontalAlignment(SwingConstants.LEFT);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(shortcut);
            LookRefresh.with(this, () -> {
                setForeground(UIManager.getColor("EditorTab.foreground"));
                shortcut.setTitleColor(UIManager.getColor("EditorTab.underlineColor"));
                Font f = UIManager.getFont("Button.font");
                shortcut.setTitleFont(f == null ? null : f.deriveFont(0.9f * f.getSize()));
            });
            setAction(a);
        }

        @Override
        protected void configurePropertiesFromAction(Action a) {
            describe(a);
        }

        @Override
        protected void actionPropertyChanged(Action a, String property) {
            describe(a);
        }

        private void describe(Action a) {
            Object name = a.getValue(Action.NAME);
            setText(name == null ? "" : Actions.cutAmpersand(name.toString()));
            Object key = a.getValue(Action.ACCELERATOR_KEY);
            shortcut.setTitle(key instanceof KeyStroke ? Actions.keyStrokeToString((KeyStroke) key) : "-");
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Color hover = getModel().isRollover() ? UIManager.getColor("EditorTab.hoverBackground") : null;
            if (hover != null) {
                g.setColor(hover);
                g.fillRect(0, 0, getWidth(), getHeight());
            }
            super.paintComponent(g);
        }
    }
}
