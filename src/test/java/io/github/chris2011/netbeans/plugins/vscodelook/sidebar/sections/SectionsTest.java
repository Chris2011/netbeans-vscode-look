package io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;
import javax.swing.JMenu;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Stack of sections: no gaps when collapsing, resizing at the header edge, header menus (SPEC.md 2j). */
public class SectionsTest {

    @Before
    @After
    public void clean() throws Exception {
        Settings.prefs().clear();
    }

    private static JPanel content(int h) {
        JPanel p = new JPanel();
        p.setPreferredSize(new java.awt.Dimension(100, h));
        return p;
    }

    private static Sections stack(Section[] out) {
        Sections s = new Sections(false);
        out[0] = s.addFixed("a", "A", content(60), true);
        out[1] = s.add("b", "B", content(300), true);
        s.setSize(200, 500);
        s.doLayout();
        return s;
    }

    @Test
    public void collapsingTheLastOpenSectionLeavesNoGapAbove() {
        Section[] s = new Section[2];
        Sections stack = stack(s);
        stack.setExpanded(s[1], false);
        stack.doLayout();
        int top = stack.getInsets().top; // the room below the tab (Spacing)
        assertEquals("first section at the top", top, s[0].getY());
        assertEquals("headers follow each other", s[0].getY() + s[0].getHeight(), s[1].getY());
        assertEquals("the last open section takes the rest", 500 - top, s[0].getHeight() + s[1].getHeight());
    }

    @Test
    public void draggingTheEdgeMovesRoomBetweenNeighbours() {
        Section[] s = new Section[2];
        Sections stack = stack(s);
        int a = Sections.contentHeight(s[0]);
        int b = Sections.contentHeight(s[1]);
        assertTrue("the sash is the top edge of the lower header", stack.onSash(s[1], 1));
        assertFalse("the first header has nothing above", stack.onSash(s[0], 1));
        stack.resizeAt(s[1], 40); // without freeze: no start sizes, nothing happens
        stack.doLayout();
        assertEquals(a, Sections.contentHeight(s[0]));
        // as the mouse does it: press (freeze), drag, layout
        java.awt.event.MouseEvent press = new java.awt.event.MouseEvent(s[1].header, java.awt.event.MouseEvent.MOUSE_PRESSED,
                0, 0, 10, 1, 10, 1, 1, false, java.awt.event.MouseEvent.BUTTON1); // y = 1: on the sash
        for (java.awt.event.MouseListener l : s[1].header.getMouseListeners()) {
            l.mousePressed(press);
        }
        stack.resizeAt(s[1], 40);
        stack.doLayout();
        assertEquals(a + 40, Sections.contentHeight(s[0]));
        assertEquals(b - 40, Sections.contentHeight(s[1]));
        stack.resizeAt(s[1], -1000);
        stack.doLayout();
        assertEquals("never smaller than the minimum", Sections.MIN, Sections.contentHeight(s[0]));
    }

    /** The line between two sections is in the middle of the pixels that can be dragged, not at their upper end. */
    @Test
    public void theSashIsAroundTheLine() {
        Section[] s = new Section[2];
        Sections stack = stack(s);
        s[0].doLayout();
        s[1].doLayout();
        assertEquals(Sections.ABOVE, Sections.SASH - 1); // the line itself is the first pixel of the header
        java.awt.Component above = s[0].getComponentAt(20, s[0].getHeight() - 1);
        assertEquals(java.awt.Cursor.N_RESIZE_CURSOR, above.getCursor().getType());
        assertEquals("the rest is the content's", s[0].content, s[0].getComponentAt(20, s[0].getHeight() - 1 - Sections.ABOVE));
        assertEquals("nothing below the last one", s[1].content, s[1].getComponentAt(20, s[1].getHeight() - 1));

        int a = Sections.contentHeight(s[0]);
        for (int id : new int[] {java.awt.event.MouseEvent.MOUSE_PRESSED, java.awt.event.MouseEvent.MOUSE_DRAGGED,
            java.awt.event.MouseEvent.MOUSE_RELEASED}) {
            int y = id == java.awt.event.MouseEvent.MOUSE_PRESSED ? 1 : 31;
            above.dispatchEvent(new java.awt.event.MouseEvent(above, id, 0, 0, 10, y, 10, y, 1, false, java.awt.event.MouseEvent.BUTTON1));
        }
        stack.doLayout();
        assertEquals(a + 30, Sections.contentHeight(s[0]));

        stack.setExpanded(s[1], false); // nothing to drag any more
        stack.doLayout();
        s[0].doLayout();
        assertEquals(s[0].content, s[0].getComponentAt(20, s[0].getHeight() - 1));
    }

    @Test
    public void aSectionOpenedFromTheKeyboardGetsRoom() {
        Section[] s = new Section[2];
        Sections stack = new Sections(false);
        s[0] = stack.add("a", "A", content(60), true);
        s[1] = stack.add("b", "B", content(60), false);
        s[0].size = 440; // dragged large before
        s[1].size = 20;
        stack.setSize(200, 500);
        stack.reveal(s[1]);
        assertTrue(s[1].expanded);
        stack.giveRoom(s[1]);
        stack.doLayout();
        assertTrue("at least a third: " + Sections.contentHeight(s[1]), Sections.contentHeight(s[1]) >= 500 / 3);
        assertTrue(Sections.contentHeight(s[0]) >= 500 / 3);
    }

    /** Painted, also on scaled displays: as many free rows above the capitals (below the line) as below, chevron level. */
    @Test
    public void capitalsSitExactlyInTheMiddle() {
        for (boolean divider : new boolean[] {false, true}) {
            for (double scale : new double[] {1, 1.25, 1.5, 1.75, 2}) {
                for (int y : new int[] {0, 3, 7}) { // where the header is in the window: rounding differs
                    SectionHeader h = new SectionHeader();
                    h.setText("HEHEH");
                    h.chevron(true);
                    h.setDivider(divider);
                    h.setBackground(java.awt.Color.WHITE);
                    h.setForeground(java.awt.Color.BLACK);
                    h.setSize(160, h.getPreferredSize().height);
                    int bottom = (int) Math.round((y + h.getHeight()) * scale);
                    int top = (int) Math.round((y + (divider ? 1 : 0)) * scale);
                    java.awt.image.BufferedImage img = new java.awt.image.BufferedImage((int) (160 * scale), bottom,
                            java.awt.image.BufferedImage.TYPE_INT_RGB);
                    java.awt.Graphics2D g = img.createGraphics();
                    g.setColor(java.awt.Color.WHITE);
                    g.fillRect(0, 0, img.getWidth(), img.getHeight());
                    g.scale(scale, scale);
                    g.translate(0, y);
                    h.paint(g);
                    int textX = (int) ((6 + h.getIcon().getIconWidth() + 2) * scale);
                    int[] text = ink(img, textX, img.getWidth(), top);
                    int[] chevron = ink(img, 0, textX, top);
                    int above = text[0] - top;
                    int below = bottom - 1 - text[1];
                    String at = "scale " + scale + ", y " + y + ", line " + divider + ": ";
                    assertTrue(at + "above " + above + ", below " + below, Math.abs(above - below) <= 1);
                    assertTrue(at + "chevron " + Arrays.toString(chevron) + ", text " + Arrays.toString(text),
                            Math.abs(chevron[0] + chevron[1] - text[0] - text[1]) <= 2);
                }
            }
        }
    }

    /** First and last row with dark pixels (the letters, not their soft edge). */
    private static int[] ink(java.awt.image.BufferedImage img, int x0, int x1, int y0) {
        int[] rows = {-1, -1};
        for (int y = y0; y < img.getHeight(); y++) {
            for (int x = x0; x < x1; x++) {
                if ((img.getRGB(x, y) & 0xFF) < 110) {
                    rows[0] = rows[0] < 0 ? y : rows[0];
                    rows[1] = y;
                }
            }
        }
        assertTrue("nothing painted", rows[0] >= 0);
        return rows;
    }

    @Test
    public void menusSkipMissingActionsAndExtraSeparators() {
        JPopupMenu menu = new JPopupMenu();
        HeaderActions.fill(menu, Arrays.asList(HeaderActions.SEPARATOR, HeaderActions.action("One", null, () -> { }),
                null, HeaderActions.SEPARATOR, HeaderActions.SEPARATOR, HeaderActions.submenu("Empty", (Object) null),
                HeaderActions.action("Two", null, () -> { }), HeaderActions.SEPARATOR));
        assertEquals(3, menu.getComponentCount());
        assertTrue(menu.getComponent(1) instanceof JPopupMenu.Separator);
        JMenu sort = HeaderActions.sortBy("b", new String[] {"a", "b"}, new String[] {"A", "B"}, v -> { });
        assertTrue(sort.getItem(1).isSelected());
        assertFalse(sort.getItem(0).isSelected());
    }

    @Test
    public void headerButtonsOnlyWhileHoveredAndOpen() {
        Section[] s = new Section[2];
        Sections stack = stack(s);
        s[1].header.setActions(new HeaderActions(List.of(HeaderActions.collapseAll()), () -> List.of()));
        assertEquals(2, s[1].header.actionButtons().size());
        assertFalse(s[1].header.actionsShown());
        SectionHeader.setHovered(s[1].header);
        assertTrue(s[1].header.actionsShown());
        stack.setExpanded(s[1], false);
        assertFalse("closed sections show no actions", s[1].header.actionsShown());
        SectionHeader.setHovered(null);
    }
}
