package io.github.chris2011.netbeans.plugins.vscodelook.panel;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** What a toast shows of the details. */
public class ToastsTest {

    @Test
    public void longDetailsAreCut() {
        assertEquals("short", Toasts.cut("short"));
        String cut = Toasts.cut("x".repeat(Toasts.TEXT_MAX + 50));
        assertEquals(Toasts.TEXT_MAX + 1, cut.length());
        assertTrue(cut.endsWith("…"));
    }

    @Test
    public void detailsAreTextNotHtml() {
        assertEquals("a &lt;b&gt; &amp; c<br>d", Toasts.esc("a <b> & c\nd"));
    }
}
