package io.github.chris2011.netbeans.plugins.vscodelook.project;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.ArrayList;
import java.util.List;
import javax.swing.Action;
import javax.swing.JButton;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.netbeans.api.project.Project;
import org.netbeans.spi.project.ActionProvider;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.nodes.AbstractNode;
import org.openide.nodes.Children;
import org.openide.nodes.Node;
import org.openide.util.Lookup;
import org.openide.util.lookup.Lookups;

/** Project commands of a project window: on the selected project, never on another one instead. */
public class ProjectCommandsTest {

    private static final String BUILD = "Actions/Project/org-netbeans-modules-project-ui-BuildMainProject.instance";

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();
    private final List<String> done = new ArrayList<>();
    private FileObject dir;
    private FileObject definition;

    @Before
    public void files() throws Exception {
        dir = FileUtil.toFileObject(FileUtil.normalizeFile(tmp.newFolder("b")));
        definition = FileUtil.createData(FileUtil.createMemoryFileSystem().getRoot(), BUILD);
    }

    private Project project(String... commands) {
        ActionProvider actions = new ActionProvider() {
            @Override
            public String[] getSupportedActions() {
                return commands;
            }

            @Override
            public void invokeAction(String command, Lookup context) {
                done.add(command);
            }

            @Override
            public boolean isActionEnabled(String command, Lookup context) {
                return true;
            }
        };
        return new Project() {
            @Override
            public FileObject getProjectDirectory() {
                return dir;
            }

            @Override
            public Lookup getLookup() {
                return Lookups.singleton(actions);
            }
        };
    }

    @Test
    public void aNodeWithoutAFileBelongsToTheProjectAboveIt() {
        Node dependencies = new AbstractNode(Children.LEAF);
        Children.Array children = new Children.Array();
        children.add(new Node[] {dependencies});
        Node project = new AbstractNode(children, Lookups.singleton(project()));
        assertEquals(FileUtil.toFile(dir), ProjectCommands.fileOf(new Node[] {project}));
        assertEquals(FileUtil.toFile(dir), ProjectCommands.fileOf(new Node[] {dependencies}));
        assertNull(ProjectCommands.fileOf(new Node[0]));
        assertNull(ProjectCommands.fileOf(new Node[] {new AbstractNode(Children.LEAF)}));
    }

    @Test
    public void theMenuEntryNamesAndBuildsTheSelectedProject() throws Exception {
        assertNull("nothing selected: NetBeans' own entry", ProjectCommands.menuAction(definition, null));
        assertNull("another entry", ProjectCommands.menuAction(dir, project()));
        Action a = ProjectCommands.menuAction(definition, project(ActionProvider.COMMAND_BUILD));
        assertEquals("&Build Project (b)", a.getValue(Action.NAME));
        a.actionPerformed(null);
        assertEquals(List.of(ActionProvider.COMMAND_BUILD), done);
        assertEquals(false, ProjectCommands.menuAction(definition, project()).isEnabled());
    }

    @Test
    public void aToolBarButtonDoesWhatItDidWithoutASelection() {
        Project[] selected = {null};
        JButton b = new JButton();
        b.addActionListener(e -> done.add("before"));
        ProjectCommands.follow(b, definition, () -> selected[0]);
        b.doClick(0);
        selected[0] = project(ActionProvider.COMMAND_BUILD);
        b.doClick(0);
        selected[0] = project(); // cannot build: not the other project instead
        b.doClick(0);
        assertEquals(List.of("before", ActionProvider.COMMAND_BUILD), done);
    }
}
