package io.github.chris2011.netbeans.plugins.vscodelook.panel;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.GridBagLayout;
import java.awt.LayoutManager;
import javax.swing.AbstractButton;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.event.HyperlinkListener;
import javax.swing.plaf.UIResource;
import javax.swing.text.JTextComponent;

/**
 * A copy of the details a notification brings as a component (e.g. "Show Details" and the exception of an Unexpected
 * Exception): the original can be in one place only, NetBeans' own Notifications. Texts, icons and layout are copied; a
 * button of the copy presses the original one, so it does what it does there.
 */
final class DetailsCopy {

    private DetailsCopy() {
    }

    /** Null when there is nothing to show of {@code c} (a component this does not know). */
    static JComponent of(Component c) {
        if (c instanceof JLabel) {
            JLabel from = (JLabel) c;
            return look(from, new JLabel(from.getText(), from.getIcon(), from.getHorizontalAlignment()));
        }
        if (c instanceof AbstractButton) {
            return button((AbstractButton) c);
        }
        if (c instanceof JEditorPane) {
            JEditorPane from = (JEditorPane) c;
            JEditorPane to = new JEditorPane(from.getContentType(), from.getText());
            for (HyperlinkListener l : from.getHyperlinkListeners()) {
                to.addHyperlinkListener(l);
            }
            to.setEditable(false);
            to.setOpaque(false);
            return look(from, to);
        }
        if (c instanceof JTextComponent) {
            JTextArea to = new JTextArea(((JTextComponent) c).getText());
            to.setEditable(false);
            to.setOpaque(false);
            return look((JComponent) c, to);
        }
        return c instanceof Container ? container((Container) c) : null;
    }

    private static JComponent button(AbstractButton from) {
        JButton to = new JButton(from.getText(), from.getIcon());
        to.setEnabled(from.isEnabled());
        to.setFocusable(from.isFocusable());
        to.setBorderPainted(from.isBorderPainted());
        to.setFocusPainted(from.isFocusPainted());
        to.setContentAreaFilled(from.isContentAreaFilled());
        to.setOpaque(from.isOpaque());
        if (!(from.getBorder() instanceof UIResource)) {
            to.setBorder(from.getBorder());
        }
        to.addActionListener(e -> from.doClick(0)); // its listeners see the button they know
        return look(from, to);
    }

    private static JComponent container(Container from) {
        JPanel to = new JPanel();
        to.setOpaque(false);
        LayoutManager layout = from.getLayout();
        to.setLayout(layout instanceof GridBagLayout ? new GridBagLayout()
                : layout instanceof BorderLayout ? new BorderLayout(((BorderLayout) layout).getHgap(), ((BorderLayout) layout).getVgap())
                : new BoxLayout(to, BoxLayout.Y_AXIS));
        for (Component child : from.getComponents()) {
            JComponent copy = child.isVisible() ? of(child) : null;
            if (copy != null) {
                to.add(copy, layout instanceof GridBagLayout ? ((GridBagLayout) layout).getConstraints(child)
                        : layout instanceof BorderLayout ? ((BorderLayout) layout).getConstraints(child) : null);
            }
        }
        return to.getComponentCount() == 0 ? null : to;
    }

    /** Font, color, cursor and tooltip somebody set; those of the look and feel come from the one in use now. */
    private static JComponent look(JComponent from, JComponent to) {
        if (from.isFontSet() && !(from.getFont() instanceof UIResource)) {
            to.setFont(from.getFont());
        }
        if (from.isForegroundSet() && !(from.getForeground() instanceof UIResource)) {
            to.setForeground(from.getForeground());
        }
        if (from.isCursorSet()) {
            to.setCursor(from.getCursor());
        }
        to.setToolTipText(from.getToolTipText());
        return to;
    }
}
