package io.github.chris2011.netbeans.plugins.vscodelook.explorer;

import java.awt.Image;
import java.beans.PropertyChangeListener;
import java.util.HashSet;
import java.util.Set;
import javax.swing.event.ChangeListener;
import org.netbeans.api.project.FileOwnerQuery;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ProjectUtils;
import org.netbeans.api.project.SourceGroup;
import org.netbeans.api.project.Sources;
import org.netbeans.api.project.ui.OpenProjects;
import org.netbeans.spi.project.ProjectIconAnnotator;
import org.openide.filesystems.FileChangeAdapter;
import org.openide.filesystems.FileChangeListener;
import org.openide.filesystems.FileEvent;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileStateInvalidException;
import org.openide.filesystems.FileStatusEvent;
import org.openide.filesystems.FileStatusListener;
import org.openide.filesystems.FileSystem;
import org.openide.filesystems.FileUIUtils;
import org.openide.filesystems.FileUtil;
import org.openide.filesystems.ImageDecorator;
import org.openide.nodes.Children;
import org.openide.nodes.FilterNode;
import org.openide.nodes.Node;
import org.openide.util.Lookup;
import org.openide.util.RequestProcessor;
import org.openide.util.WeakListeners;
import org.openide.xml.XMLUtil;

/**
 * A project in the explorer, decorated like in NetBeans' Projects and Files windows: versioning label behind the name
 * (Git: branch, incoming and outgoing commits), the blue badge on the icon when files have changes, broken-project
 * badge, the main project in bold. As NetBeans does, the decorators get the project's root folders and the files
 * directly in them: with the project folder alone, Git labels only the repository root.
 */
final class VcsNameNode extends FilterNode {

    private static final RequestProcessor RP = new RequestProcessor(VcsNameNode.class);
    /** Stands for the name while the label is added: the Git decorator escapes it, an HTML name would be shown raw. */
    private static final String NAME = "\u0001name\u0001";

    private final Project project;
    private final boolean physical;
    private volatile Set<FileObject> files = Set.of();
    private final RequestProcessor.Task read = RP.create(this::readFiles);
    private final FileStatusListener status = this::statusChanged;
    private final ChangeListener sources = e -> read.schedule(200);
    private final FileChangeListener children = new FileChangeAdapter() {
        @Override
        public void fileDataCreated(FileEvent fe) {
            read.schedule(500);
        }

        @Override
        public void fileFolderCreated(FileEvent fe) {
            read.schedule(500);
        }

        @Override
        public void fileDeleted(FileEvent fe) {
            read.schedule(500);
        }
    };
    private final PropertyChangeListener main = e -> {
        if (OpenProjects.PROPERTY_MAIN_PROJECT.equals(e.getPropertyName())) {
            fireDisplayNameChange(null, null);
        }
    };

    /** The project's logical view. */
    VcsNameNode(Node logical, Project project) {
        this(logical, null, project, false);
    }

    /** The project's folder, shown with the project's name. */
    static VcsNameNode files(Node folder, Children children, Project project) {
        return new VcsNameNode(folder, children, project, true);
    }

    private VcsNameNode(Node original, Children children, Project project, boolean physical) {
        super(original, children);
        this.project = project;
        this.physical = physical;
        FileObject dir = project.getProjectDirectory();
        try {
            FileSystem fs = dir.getFileSystem();
            fs.addFileStatusListener(WeakListeners.create(FileStatusListener.class, status, fs));
        } catch (FileStateInvalidException ex) {
            // folder gone: no decorations
        }
        dir.addFileChangeListener(FileUtil.weakFileChangeListener(this.children, dir));
        Sources s = ProjectUtils.getSources(project);
        s.addChangeListener(WeakListeners.change(sources, s));
        OpenProjects.getDefault().addPropertyChangeListener(WeakListeners.propertyChange(main, OpenProjects.getDefault()));
        read.schedule(0);
    }

    private void readFiles() {
        Set<FileObject> all = new HashSet<>();
        FileObject dir = project.getProjectDirectory();
        for (SourceGroup g : ProjectUtils.getSources(project).getSourceGroups(Sources.TYPE_GENERIC)) {
            FileObject root = g.getRootFolder();
            if (root.equals(dir)) {
                for (FileObject child : root.getChildren()) {
                    Project owner = FileOwnerQuery.getOwner(child);
                    if (owner != null && owner.getProjectDirectory().equals(dir)) { // not those of subprojects
                        all.add(child);
                    }
                }
            }
            all.add(root);
        }
        files = all;
        fireDisplayNameChange(null, null);
        fireIconChange();
        fireOpenedIconChange();
    }

    private void statusChanged(FileStatusEvent e) {
        if (files.stream().noneMatch(e::hasChanged)) {
            return;
        }
        if (e.isNameChange()) {
            fireDisplayNameChange(null, null);
        }
        if (e.isIconChange()) {
            fireIconChange();
            fireOpenedIconChange();
        }
    }

    @Override
    public String getDisplayName() {
        return physical ? ProjectUtils.getInformation(project).getDisplayName() : super.getDisplayName();
    }

    @Override
    public String getHtmlDisplayName() {
        String own = physical ? null : getOriginal().getHtmlDisplayName();
        String name = own != null ? own : escape(getDisplayName());
        Set<FileObject> f = files;
        if (!f.isEmpty()) {
            try {
                name = label(name, f.iterator().next().getFileSystem().getDecorator().annotateNameHtml(NAME, f));
            } catch (FileStateInvalidException ex) {
                // folder gone: no label
            }
        }
        return project.equals(OpenProjects.getDefault().getMainProject()) ? "<b>" + name + "</b>" : name;
    }

    /** {@code annotated} (a label around {@link #NAME}) with the real name, unless the name has the label already. */
    static String label(String name, String annotated) {
        if (annotated == null || !annotated.contains(NAME)) {
            return name;
        }
        String label = annotated.substring(annotated.indexOf(NAME) + NAME.length());
        return !label.isBlank() && name.contains(label.trim()) ? name : annotated.replace(NAME, name);
    }

    @Override
    public Image getIcon(int type) {
        return decorate(super.getIcon(type), type, false);
    }

    @Override
    public Image getOpenedIcon(int type) {
        return decorate(super.getOpenedIcon(type), type, true);
    }

    private Image decorate(Image icon, int type, boolean opened) {
        Image out = icon;
        Set<FileObject> f = files;
        if (!f.isEmpty()) {
            try {
                ImageDecorator d = FileUIUtils.getImageDecorator(f.iterator().next().getFileSystem());
                out = d == null ? out : d.annotateIcon(out, type, f);
            } catch (FileStateInvalidException ex) {
                // folder gone: no badge
            }
        }
        for (ProjectIconAnnotator a : Lookup.getDefault().lookupAll(ProjectIconAnnotator.class)) {
            out = a.annotateIcon(project, out, opened);
        }
        return out;
    }

    private static String escape(String s) {
        try {
            return XMLUtil.toElementContent(s);
        } catch (java.io.CharConversionException ex) {
            return s;
        }
    }
}
