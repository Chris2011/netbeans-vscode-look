package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import javax.swing.KeyStroke;
import javax.swing.text.DefaultEditorKit;
import org.junit.Test;

public class CommitMessageTest {

    @Test
    public void oneLineGrowsWithLinesUpToTheLimit() {
        CommitMessage m = new CommitMessage();
        assertEquals(1, m.getRows());
        assertFalse(m.getLineWrap());
        m.setText("subject\n\nbody");
        assertEquals(3, m.getRows());
        m.setText("x\n".repeat(30));
        assertEquals(CommitMessage.MAX_ROWS, m.getRows());
        m.setText("");
        assertEquals(1, m.getRows());
    }

    @Test
    public void shiftEnterIsANewLineAndTheRulerSitsAtColumn72() {
        CommitMessage m = new CommitMessage();
        assertEquals(DefaultEditorKit.insertBreakAction,
                m.getInputMap().get(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.SHIFT_DOWN_MASK)));
        int w = m.getFontMetrics(m.getFont()).charWidth('0');
        assertEquals(w, m.getFontMetrics(m.getFont()).charWidth('W')); // monospaced: the column is exact
        assertEquals(m.getInsets().left + 72 * w, m.rulerX());
    }
}
