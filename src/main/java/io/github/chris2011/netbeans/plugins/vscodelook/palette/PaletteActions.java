package io.github.chris2011.netbeans.plugins.vscodelook.palette;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import org.openide.awt.ActionID;
import org.openide.awt.ActionReference;
import org.openide.awt.ActionRegistration;
import org.openide.util.NbBundle.Messages;

/** Menu entries (Navigate menu) and keymap-assignable actions for the palette (SPEC.md 2b). */
public final class PaletteActions {

    private PaletteActions() {
    }

    @ActionID(category = "Edit", id = "io.github.chris2011.netbeans.plugins.vscodelook.SearchEverywhere")
    @ActionRegistration(displayName = "#CTL_SearchEverywhere")
    @ActionReference(path = "Menu/GoTo", position = 1)
    @Messages("CTL_SearchEverywhere=Search Everywhere…")
    public static final class SearchEverywhere implements ActionListener {
        @Override
        public void actionPerformed(ActionEvent e) {
            Palette.open(Palette.Mode.EVERYWHERE);
        }
    }

    @ActionID(category = "Edit", id = "io.github.chris2011.netbeans.plugins.vscodelook.QuickOpenFile")
    @ActionRegistration(displayName = "#CTL_QuickOpenFile")
    @ActionReference(path = "Menu/GoTo", position = 2)
    @Messages("CTL_QuickOpenFile=Quick Open File…")
    public static final class QuickOpenFile implements ActionListener {
        @Override
        public void actionPerformed(ActionEvent e) {
            Palette.open(Palette.Mode.FILES);
        }
    }

    @ActionID(category = "Edit", id = "io.github.chris2011.netbeans.plugins.vscodelook.CommandPalette")
    @ActionRegistration(displayName = "#CTL_CommandPalette")
    @ActionReference(path = "Menu/GoTo", position = 3)
    @Messages("CTL_CommandPalette=Command Palette…")
    public static final class CommandPalette implements ActionListener {
        @Override
        public void actionPerformed(ActionEvent e) {
            Palette.open(Palette.Mode.COMMANDS);
        }
    }
}
