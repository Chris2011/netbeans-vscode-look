package io.github.chris2011.netbeans.plugins.vscodelook.contrib;

import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityItem;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JLabel;
import org.junit.Test;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.nodes.AbstractNode;
import org.openide.nodes.Children;

/** The layer contract other plugins use to appear in the activity bar and the Explorer (EXTENDING.md). */
public class ContributionsTest {

    @Test
    public void windowEntriesNeedAnInstalledWindowViewEntriesRegisterAFactory() throws Exception {
        FileObject config = FileUtil.createMemoryFileSystem().getRoot();
        FileUtil.createData(config, "Windows2/Components/OpenFilesListTopComponent.settings");
        FileObject opened = FileUtil.createData(config, "VSCodeLook/ActivityBar/openedfiles");
        opened.setAttribute("displayName", "Opened Files");
        opened.setAttribute("topComponentId", "OpenFilesListTopComponent");
        opened.setAttribute("position", 100);
        FileObject missing = FileUtil.createData(config, "VSCodeLook/ActivityBar/notinstalled");
        missing.setAttribute("topComponentId", "SomePluginThatIsNotThere");
        missing.setAttribute("position", 200);
        JLabel todo = new JLabel("todo");
        FileObject view = FileUtil.createData(config, "VSCodeLook/ActivityBar/todo");
        view.setAttribute("displayName", "TODOs");
        view.setAttribute("icon", "org/example/todo.svg");
        view.setAttribute("instanceCreate", todo);
        view.setAttribute("position", 300);

        List<String> registered = new ArrayList<>();
        List<JComponent> made = new ArrayList<>();
        List<ActivityItem> items = Contributions.activityItems(config, (id, title, factory) -> {
            registered.add(id + "=" + title);
            made.add(factory.get());
        });

        assertEquals(2, items.size());
        ActivityItem w = items.get(0);
        assertEquals("Opened Files", w.name);
        assertEquals("OpenFilesListTopComponent", w.windowId);
        assertTrue("windows go into the side bar column", w.sideBar);
        assertNull(w.viewId);
        ActivityItem v = items.get(1);
        assertEquals("ext:todo", v.viewId);
        assertEquals("org/example/todo.svg", v.icon);
        assertEquals(List.of("ext:todo=TODOs"), registered);
        assertSame(todo, made.get(0));
    }

    @Test
    public void explorerSectionsAcceptComponentsAndNodes() throws Exception {
        FileObject config = FileUtil.createMemoryFileSystem().getRoot();
        FileObject a = FileUtil.createData(config, "VSCodeLook/ExplorerSections/outline");
        a.setAttribute("displayName", "Outline");
        a.setAttribute("expanded", true);
        a.setAttribute("instanceCreate", new JLabel("outline")); // the memory file system keeps only serializable values
        FileObject b = FileUtil.createData(config, "VSCodeLook/ExplorerSections/broken");

        List<Contributions.Section> sections = Contributions.explorerSections(config);

        assertEquals(2, sections.size());
        Contributions.Section outline = sections.stream().filter(s -> s.title.equals("Outline")).findFirst().orElseThrow();
        assertTrue(outline.expanded);
        assertTrue(outline.content.apply(io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope.MAIN) instanceof JLabel);
        JComponent[] tree = new JComponent[1];
        javax.swing.SwingUtilities.invokeAndWait(() -> tree[0] = Contributions.toComponent(new AbstractNode(Children.LEAF), "x"));
        assertTrue("a Node becomes a tree (built on the EDT, as in the IDE)", tree[0] instanceof NodeTree);
        JComponent refused = Contributions.toComponent(new org.openide.windows.TopComponent(), "x");
        assertTrue("windows are refused, got " + refused.getClass(), refused instanceof JLabel);
        Contributions.Section broken = sections.stream().filter(s -> s.key.endsWith("broken")).findFirst().orElseThrow();
        assertFalse(broken.expanded);
        assertTrue("no factory: a hint instead of a crash", broken.content.apply(io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope.MAIN) instanceof JLabel);
    }

    @Test
    public void noFoldersNoContributions() {
        FileObject config = FileUtil.createMemoryFileSystem().getRoot();
        assertTrue(Contributions.activityItems(config, (id, t, f) -> { }).isEmpty());
        assertTrue(Contributions.explorerSections(config).isEmpty());
    }
}
