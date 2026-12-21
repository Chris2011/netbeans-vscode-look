package io.github.chris2011.netbeans.plugins.vscodelook.palette;

import static org.junit.Assert.assertEquals;

import java.awt.Dimension;
import java.util.List;
import org.junit.Test;

/** A click on a segment picks that state, not the next one (Zoom at 175, a click on 100 is 100). */
public class ToggleViewTest {

    @Test
    public void clickedSegmentIsTheState() {
        List<String> states = List.of("70", "80", "90", "100", "110", "125", "150", "175", "200");
        int[] now = {7};
        PaletteItem.Toggle toggle = new PaletteItem.Toggle(states, () -> now[0], i -> now[0] = i);
        ToggleView view = new ToggleView();
        view.set(toggle, true);
        Dimension d = view.getPreferredSize();
        view.setSize(d.width + 40, d.height); // the row is wider: segments sit at the right
        java.awt.FontMetrics fm = view.getFontMetrics(javax.swing.UIManager.getFont("Label.font")
                .deriveFont(javax.swing.UIManager.getFont("Label.font").getSize2D() - 1f));
        int x = 40;
        for (int i = 0; i < states.size(); i++) {
            int w = fm.stringWidth(states.get(i)) + 14;
            assertEquals(states.get(i), i, view.stateAt(x + w / 2));
            x += w;
        }
        assertEquals("left of the segments", -1, view.stateAt(10));
    }

    @Test
    public void switchFlips() {
        int[] now = {0};
        PaletteItem.Toggle toggle = new PaletteItem.Toggle(List.of("Off", "On"), () -> now[0], i -> now[0] = i);
        ToggleView view = new ToggleView();
        view.set(toggle, true);
        view.setSize(100, 18);
        assertEquals(1, view.stateAt(90));
        assertEquals(-1, view.stateAt(10));
    }
}
