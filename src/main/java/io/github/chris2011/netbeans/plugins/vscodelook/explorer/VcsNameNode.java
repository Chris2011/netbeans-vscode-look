package io.github.chris2011.netbeans.plugins.vscodelook.explorer;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.scm.GitChanges;
import java.awt.Image;
import java.beans.PropertyChangeListener;
import java.io.File;
import java.util.HashSet;
import java.util.Set;
import javax.swing.event.ChangeListener;
import org.netbeans.api.project.FileOwnerQuery;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ProjectUtils;
import org.netbeans.api.project.SourceGroup;
import org.netbeans.api.project.Sources;
import org.netbeans.api.project.ui.OpenProjects;
import org.netbeans.api.queries.SharabilityQuery;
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
 * The branch does not depend on them: their label is missing until Git has looked at the files and again whenever
 * NetBeans' cache for labels forgets it, and before the first commit it is "[0000000...]".
 */
final class VcsNameNode extends FilterNode {

    private static final RequestProcessor RP = new RequestProcessor(VcsNameNode.class);
    /** Stands for the name while the label is added: the Git decorator escapes it, an HTML name would be shown raw. */
    private static final String NAME = "\u0001name\u0001";

    private final Project project;
    private final boolean physical;
    private volatile Set<FileObject> files = Set.of();
    /** The branch of the project's repository; "" without one, or when the repository ignores the project. */
    private volatile String branch = "";
    /** The decorator's last label as text (it also has the incoming and outgoing commits). */
    private volatile String lastLabel = "";
    private File head;
    private final RequestProcessor.Task readBranch = RP.create(this::readBranch);
    private final FileChangeListener checkout = new FileChangeAdapter() {
        @Override
        public void fileChanged(FileEvent fe) {
            readBranch.schedule(100);
        }

        @Override
        public void fileDataCreated(FileEvent fe) { // Git replaces HEAD
            readBranch.schedule(100);
        }
    };
    private final RequestProcessor.Task read = RP.create(this::readFiles);
    /** The label the trees were told of; null: to be made. Icons are not kept: each tree does that itself. */
    private volatile String html;
    /** Versioning events come in bursts: one look at the label after them. */
    private final RequestProcessor.Task labels = RP.create(this::checkLabel);
    private final RequestProcessor.Task badges = RP.create(this::iconChanged);
    private final org.openide.nodes.NodeListener original = new org.openide.nodes.NodeAdapter() {
        @Override
        public void propertyChange(java.beans.PropertyChangeEvent e) {
            if (PROP_ICON.equals(e.getPropertyName()) || PROP_OPENED_ICON.equals(e.getPropertyName())) {
                badges.schedule(0);
            } else if (PROP_DISPLAY_NAME.equals(e.getPropertyName())) {
                labels.schedule(0);
            }
        }
    };
    private final FileStatusListener status = this::statusChanged;
    private final ChangeListener sources = e -> read.schedule(200);
    private final ChangeListener annotator = e -> badges.schedule(50);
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
            labels.schedule(0);
        }
    };

    /** The project's logical view. */
    VcsNameNode(Node logical, Project project) {
        this(logical, contents(logical), project, false);
    }

    private static org.openide.nodes.Children contents(Node logical) {
        return logical.isLeaf() ? null : io.github.chris2011.netbeans.plugins.vscodelook.structure.StructureNodes.of(logical);
    }

    /** With "Project Groups", also for several projects. */
    @Override
    public javax.swing.Action[] getActions(boolean context) {
        java.util.List<javax.swing.Action> all = new java.util.ArrayList<>(java.util.Arrays.asList(super.getActions(context)));
        all.add(null);
        all.add(io.github.chris2011.netbeans.plugins.vscodelook.groups.GroupsMenu.INSTANCE);
        return all.toArray(new javax.swing.Action[0]);
    }

    /** The project's folder, shown with the project's name. */
    static VcsNameNode files(Node folder, org.openide.nodes.Children children, Project project) {
        return new VcsNameNode(folder, children, project, true);
    }

    private VcsNameNode(Node original, org.openide.nodes.Children children, Project project, boolean physical) {
        super(original, children);
        this.project = project;
        this.physical = physical;
        original.addNodeListener(org.openide.nodes.NodeOp.weakNodeListener(this.original, original));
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
        for (ProjectIconAnnotator a : Lookup.getDefault().lookupAll(ProjectIconAnnotator.class)) {
            a.addChangeListener(WeakListeners.change(annotator, a));
        }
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
        readBranch();
        checkLabel();
        iconChanged();
    }

    /** Makes the label again; the tree hears of it only when it is another one. */
    private void checkLabel() {
        String before = html;
        String now = makeHtml();
        html = now;
        if (!now.equals(before)) {
            fireDisplayNameChange(null, null);
        }
    }

    private void iconChanged() {
        fireIconChange();
        fireOpenedIconChange();
    }

    private void readBranch() {
        FileObject folder = project.getProjectDirectory();
        File dir = FileUtil.toFile(folder);
        File now = GitChanges.headOf(dir);
        synchronized (checkout) {
            if (now != null && !now.equals(head)) {
                if (head != null) {
                    FileUtil.removeFileChangeListener(checkout, head);
                }
                head = now;
                FileUtil.addFileChangeListener(checkout, head); // held weakly
            }
        }
        boolean ignored = now != null && !new File(dir, ".git").exists()
                && SharabilityQuery.getSharability(folder) == SharabilityQuery.Sharability.NOT_SHARABLE;
        String b = now == null || ignored ? "" : GitChanges.branchOf(dir);
        if (!b.equals(branch)) {
            branch = b;
            checkLabel();
        }
    }

    private void statusChanged(FileStatusEvent e) {
        if (files.stream().noneMatch(e::hasChanged)) {
            return;
        }
        if (e.isNameChange()) {
            readBranch.schedule(100);
            labels.schedule(50);
        }
        if (e.isIconChange()) {
            badges.schedule(50);
        }
    }

    @Override
    public String getDisplayName() {
        return physical ? ProjectUtils.getInformation(project).getDisplayName() : super.getDisplayName();
    }

    @Override
    public String getHtmlDisplayName() {
        String h = html;
        if (h == null) {
            html = h = makeHtml();
        }
        return h;
    }

    private String makeHtml() {
        String own = physical ? null : getOriginal().getHtmlDisplayName();
        String name = own != null ? own : escape(getDisplayName());
        Set<FileObject> f = files;
        if (!f.isEmpty()) {
            try {
                String annotated = f.iterator().next().getFileSystem().getDecorator().annotateNameHtml(NAME, f);
                String text = text(annotated);
                if (isFor(text, branch)) {
                    lastLabel = text;
                    name = label(name, annotated);
                } else if (!branch.isEmpty()) {
                    String color = Colors.hex("nb.versioning.textannotation.color", "#8C8C8C", "#767676");
                    name = label(name, NAME + "<font color=\"" + color + "\"> "
                            + (isFor(lastLabel, branch) ? lastLabel : "[" + escape(branch) + "]") + "</font>");
                }
            } catch (FileStateInvalidException ex) {
                // folder gone: no label
            }
        }
        return project.equals(OpenProjects.getDefault().getMainProject()) ? "<b>" + name + "</b>" : name;
    }

    /** The label in {@code annotated} as text, like "[main 2]"; "" without one. */
    static String text(String annotated) {
        return annotated == null || !annotated.contains(NAME) ? ""
                : annotated.substring(annotated.indexOf(NAME) + NAME.length()).replaceAll("<[^>]*>", "").trim();
    }

    /** The label is there and up to date: it names this branch (a checked out commit may be shown as its tag). */
    static boolean isFor(String label, String branch) {
        return !label.isEmpty() && !label.contains("[0000000")
                && (branch.isEmpty() || branch.matches("[0-9a-f]{7}") || label.contains(escape(branch)));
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
