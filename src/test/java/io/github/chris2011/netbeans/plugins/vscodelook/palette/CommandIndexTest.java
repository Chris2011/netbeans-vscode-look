package io.github.chris2011.netbeans.plugins.vscodelook.palette;

import static org.junit.Assert.assertEquals;

import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.List;
import org.junit.Test;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;

/** Commands and options read from a fake system file system, without instantiating anything. */
public class CommandIndexTest {

    @Test
    public void readsNamesMenuPathsAndShortcuts() throws Exception {
        FileObject config = FileUtil.createMemoryFileSystem().getRoot();
        FileObject copy = FileUtil.createData(config, "Actions/Edit/org-x-CopyAction.instance");
        copy.setAttribute("displayName", "&Copy");
        FileObject open = FileUtil.createData(config, "Actions/Project/org-x-OpenProject.instance");
        open.setAttribute("displayName", "Open Project...");
        FileUtil.createData(config, "Actions/Project/org-x-NoName.instance"); // no name, not instantiable here
        FileObject menuFile = FileUtil.createFolder(config, "Menu/File");
        menuFile.setAttribute("displayName", "&File");
        FileUtil.createData(menuFile, "open.shadow").setAttribute("originalFile", "Actions/Project/org-x-OpenProject.instance");
        FileUtil.createData(config, "Shortcuts/DS-O.shadow").setAttribute("originalFile", "Actions/Project/org-x-OpenProject.instance");
        FileUtil.createData(config, "Shortcuts/D-C.shadow").setAttribute("originalFile", "Actions/Edit/org-x-CopyAction.instance");

        List<CommandIndex.Command> commands = CommandIndex.readCommands(config, false);

        assertEquals(2, commands.size());
        CommandIndex.Command c = commands.stream().filter(x -> x.name.equals("Copy")).findFirst().orElseThrow();
        assertEquals("Edit: Copy", c.label());
        CommandIndex.Command o = commands.stream().filter(x -> x.category.equals("Project")).findFirst().orElseThrow();
        assertEquals("Open Project…", o.name);
        assertEquals("File", o.menu);
        assertEquals(KeyEvent.getModifiersExText(InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK) + "+O", o.shortcut);
    }

    @Test
    public void readsOptionCategoriesAndPanels() throws Exception {
        FileObject config = FileUtil.createMemoryFileSystem().getRoot();
        FileObject editor = FileUtil.createData(config, "OptionsDialog/Editor.instance");
        editor.setAttribute("categoryName", "Editor");
        editor.setAttribute("keywords", "code completion");
        FileObject fonts = FileUtil.createData(config, "OptionsDialog/Editor/FontsColors.instance");
        fonts.setAttribute("displayName", "Fonts & Colors");
        fonts.setAttribute("keywords", "syntax highlighting");

        List<CommandIndex.Option> options = CommandIndex.readOptions(config);

        assertEquals(2, options.size());
        assertEquals("Editor", options.get(0).path);
        assertEquals("Editor/FontsColors", options.get(1).path);
        assertEquals("Preferences: Editor › Fonts & Colors", options.get(1).label());
        assertEquals("syntax highlighting", options.get(1).keywords);
    }
}
