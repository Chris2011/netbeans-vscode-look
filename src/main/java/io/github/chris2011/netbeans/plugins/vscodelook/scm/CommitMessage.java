package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.DefaultEditorKit;

/**
 * Commit message input (SPEC.md 2d): one line high, grows with every line (Enter or Shift+Enter) up to
 * {@link #MAX_ROWS}, then scrolls. Monospaced, with a line at column {@link #RULER} (git's line length), so the
 * column is exact.
 */
public final class CommitMessage extends JTextArea {

    static final int MAX_ROWS = 10;
    static final int RULER = 72;

    public CommitMessage() {
        super(1, 20);
        setLineWrap(false);
        getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.SHIFT_DOWN_MASK), DefaultEditorKit.insertBreakAction);
        getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                fit();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                fit();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
            }
        });
    }

    @Override
    public void updateUI() { // the look and feel sets the font, monospaced again after a switch
        super.updateUI();
        Font f = getFont();
        setFont(new Font(Font.MONOSPACED, Font.PLAIN, f == null ? 13 : f.getSize()));
    }

    /** As many rows as lines, 1 to {@link #MAX_ROWS}. */
    private void fit() {
        int rows = Math.max(1, Math.min(MAX_ROWS, getLineCount()));
        if (rows != getRows()) {
            setRows(rows);
            revalidate();
        }
    }

    /** The x of the column line, in this component. */
    int rulerX() {
        return getInsets().left + RULER * getFontMetrics(getFont()).charWidth('0');
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Object placeholder = getClientProperty("JTextField.placeholderText"); // FlatLaf paints it for text fields only
        if (getDocument().getLength() == 0 && placeholder != null) {
            java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
            g2.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            java.awt.Color c = javax.swing.UIManager.getColor("TextField.placeholderForeground");
            g2.setColor(c != null ? c : java.awt.Color.GRAY);
            java.awt.Insets in = getInsets();
            g2.drawString(placeholder.toString(), in.left, in.top + g2.getFontMetrics().getAscent());
            g2.dispose();
        }
        g.setColor(Colors.color("VSCodeLook.commandCenter.border", "#3C3C3C", "#CECECE"));
        int x = rulerX();
        g.drawLine(x, 0, x, getHeight());
    }
}
