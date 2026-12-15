package io.github.chris2011.netbeans.plugins.vscodelook.project;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.util.List;
import javax.swing.JMenu;
import javax.swing.SwingUtilities;
import org.junit.After;
import org.junit.Test;

/** The "this window / new window" question (SPEC.md 3): dialog content, buttons, remembered choice, recent menu. */
public class OpenProjectE2ETest {

    @After
    public void tearDown() throws Exception {
        Settings.prefs().clear();
    }

    @Test
    public void dialogPanelAsksAndOffersToRemember() throws Exception {
        String[] texts = new String[2];
        SwingUtilities.invokeAndWait(() -> {
            OpenProjectChoicePanel panel = new OpenProjectChoicePanel();
            texts[0] = panel.message.getText();
            texts[1] = panel.remember.getText();
        });
        assertTrue(texts[0], texts[0].contains("this window") && texts[0].contains("new window"));
        assertEquals("Remember my choice", texts[1]);
    }

    @Test
    public void buttonsBecomeChoices() {
        OpenProjectAction.Decision thisWindow = OpenProjectAction.decision("This Window", "This Window", "Add", "New Window", true);
        assertEquals(OpenProjectAction.Choice.THIS_WINDOW, thisWindow.choice);
        assertTrue(thisWindow.remember);
        assertEquals(OpenProjectAction.Choice.NEW_WINDOW,
                OpenProjectAction.decision("New Window", "This Window", "Add", "New Window", false).choice);
        assertEquals(OpenProjectAction.Choice.ADD, OpenProjectAction.decision("Add", "This Window", "Add", "New Window", false).choice);
        assertNull("cancel or close", OpenProjectAction.decision(null, "This Window", "Add", "New Window", false).choice);
    }

    @Test
    public void rememberedChoiceIsReadBack() {
        assertNull(OpenProjectAction.rememberedChoice());
        OpenProjectAction.prefs().put(OpenProjectAction.PREF_CHOICE, OpenProjectAction.Choice.NEW_WINDOW.name());
        assertEquals(OpenProjectAction.Choice.NEW_WINDOW, OpenProjectAction.rememberedChoice());
        OpenProjectAction.prefs().put(OpenProjectAction.PREF_CHOICE, "garbage");
        assertNull("unknown value: ask again", OpenProjectAction.rememberedChoice());
    }

    @Test
    public void recentMenuWithoutProjectsSaysSo() throws Exception {
        JMenu[] menu = new JMenu[1];
        SwingUtilities.invokeAndWait(() -> {
            menu[0] = new JMenu("Open Recent Project");
            OpenRecentProjectAction.fill(menu[0], List.of());
        });
        assertEquals(1, menu[0].getMenuComponentCount());
        assertFalse(menu[0].getItem(0).isEnabled());
    }
}
