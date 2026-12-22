package io.github.chris2011.netbeans.plugins.vscodelook.theme;

import static org.junit.Assert.assertEquals;

import java.awt.event.MouseWheelListener;
import java.util.Arrays;
import java.util.Collections;
import javax.swing.JScrollPane;
import org.junit.Test;

/** NetBeans' editor adds its wheel listener once more with every new UI of the scroll pane. */
public class WheelOnceTest {

    @Test
    public void everyListenerStaysOnce() {
        JScrollPane pane = new JScrollPane();
        MouseWheelListener editor = e -> { };
        MouseWheelListener other = e -> { };
        for (MouseWheelListener l : new MouseWheelListener[] {editor, other, editor, editor}) {
            pane.addMouseWheelListener(l);
        }
        LookRefresh.wheelOnce(pane);
        for (MouseWheelListener l : new MouseWheelListener[] {editor, other}) {
            assertEquals(1, Collections.frequency(Arrays.asList(pane.getMouseWheelListeners()), l));
        }
    }
}
