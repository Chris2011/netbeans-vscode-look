package io.github.chris2011.netbeans.plugins.vscodelook.startup;

import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import javax.swing.event.ChangeListener;
import org.netbeans.api.java.queries.SourceForBinaryQuery;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ui.OpenProjects;
import org.netbeans.spi.java.queries.SourceForBinaryQueryImplementation;
import org.netbeans.spi.java.queries.SourceForBinaryQueryImplementation2;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.util.ChangeSupport;
import org.openide.util.RequestProcessor;
import org.openide.util.lookup.ServiceProvider;

/**
 * A JAR on a class path is read as it is unless the project that builds it is open. Without this NetBeans goes on from
 * the JAR to the sources, loads their project, and theirs, until every module of a large repository is indexed for the
 * one that is open. Go to Declaration still finds the sources.
 */
@ServiceProvider(service = SourceForBinaryQueryImplementation.class, position = 95) // after the JDK, before the projects
public final class JarsOfClosedProjects implements SourceForBinaryQueryImplementation2 {

    private static final RequestProcessor RP = new RequestProcessor(JarsOfClosedProjects.class);
    /** Answers somebody listens to. */
    private static final Set<Answer> ANSWERS = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static final RequestProcessor.Task CHANGED = RP.create(JarsOfClosedProjects::projectsChanged);

    /** Who knows the sources of open projects; null: not asked since the projects changed. */
    private static volatile List<SourceForBinaryQueryImplementation> builders;

    static {
        OpenProjects.getDefault().addPropertyChangeListener(e -> {
            if (OpenProjects.PROPERTY_OPEN_PROJECTS.equals(e.getPropertyName())) {
                CHANGED.schedule(200);
            }
        });
    }

    @Override
    public SourceForBinaryQuery.Result findSourceRoots(URL binaryRoot) {
        return null; // asked by Go to Declaration, the debugger: nothing changes for them
    }

    @Override
    public Result findSourceRoots2(URL binaryRoot) {
        if (!FastStart.isOn() || !"jar".equals(binaryRoot.getProtocol())) {
            return null;
        }
        java.io.File jar = FileUtil.archiveOrDirForURL(binaryRoot);
        return jar != null && jar.isFile() ? new Answer(binaryRoot) : null; // not built yet: its sources
    }

    private static void projectsChanged() {
        builders = null;
        for (Answer a : ANSWERS.toArray(new Answer[0])) {
            a.projectsChanged();
        }
    }

    private static List<SourceForBinaryQueryImplementation> builders() {
        List<SourceForBinaryQueryImplementation> all = builders;
        if (all == null) {
            Future<Project[]> projects = OpenProjects.getDefault().openProjects();
            if (!projects.isDone()) {
                return List.of(); // a change follows
            }
            all = new ArrayList<>();
            try {
                for (Project p : projects.get()) {
                    SourceForBinaryQueryImplementation q = p.getLookup().lookup(SourceForBinaryQueryImplementation.class);
                    if (q != null) {
                        all.add(q);
                    }
                }
            } catch (InterruptedException | ExecutionException ex) {
                return List.of();
            }
            builders = all;
        }
        return all;
    }

    /** Folders with sources an open project builds {@code jar} from; not archives with sources. */
    private static boolean isBuiltByOpenProject(URL jar) {
        for (SourceForBinaryQueryImplementation q : builders()) {
            SourceForBinaryQuery.Result r = q.findSourceRoots(jar);
            if (r != null && r.getRoots().length > 0) {
                return r instanceof Result ? ((Result) r).preferSources()
                        : Arrays.stream(r.getRoots()).allMatch(f -> FileUtil.getArchiveFile(f) == null);
            }
        }
        return false;
    }

    private static final class Answer implements Result {

        private final URL jar;
        private final ChangeSupport changes = new ChangeSupport(this);
        private volatile Boolean sources;

        Answer(URL jar) {
            this.jar = jar;
        }

        @Override
        public boolean preferSources() {
            Boolean s = sources;
            if (s == null) {
                s = isBuiltByOpenProject(jar);
                sources = s;
            }
            return s;
        }

        @Override
        public FileObject[] getRoots() {
            return SourceForBinaryQuery.findSourceRoots(jar).getRoots();
        }

        void projectsChanged() {
            Boolean before = sources;
            if (before != null && before != isBuiltByOpenProject(jar)) {
                sources = !before;
                changes.fireChange();
            }
        }

        @Override
        public void addChangeListener(ChangeListener l) {
            changes.addChangeListener(l);
            ANSWERS.add(this);
        }

        @Override
        public void removeChangeListener(ChangeListener l) {
            changes.removeChangeListener(l);
        }
    }
}
