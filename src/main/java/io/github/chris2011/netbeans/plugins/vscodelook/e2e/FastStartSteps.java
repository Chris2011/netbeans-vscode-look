package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.startup.FastStart;
import java.io.OutputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import javax.swing.event.ChangeListener;
import org.netbeans.api.java.queries.SourceForBinaryQuery;
import org.netbeans.api.java.source.ClassIndex;
import org.netbeans.api.java.source.ClasspathInfo;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ProjectManager;
import org.netbeans.api.project.ui.OpenProjects;
import org.netbeans.modules.parsing.api.indexing.IndexingManager;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.util.lookup.Lookups;

/** What the index reads for a JAR, and which tasks NetBeans starts with. */
final class FastStartSteps extends E2ESupport {

    private static final String NO_SCAN = "netbeans.indexing.noRootsScan";

    Boolean jarOfAClosedProjectIsReadAsItIs() throws Exception {
        Path dir = Files.createTempDirectory("faststart").toRealPath();
        Path jar = library(dir);
        URL url = FileUtil.urlForArchiveOrDir(jar.toFile());
        Project project = ProjectManager.getDefault().findProject(FileUtil.toFileObject(FileUtil.normalizeFile(dir.toFile())));
        SourceForBinaryQuery.Result2 result = SourceForBinaryQuery.findSourceRoots2(url);
        AtomicInteger changes = new AtomicInteger();
        ChangeListener listener = e -> changes.incrementAndGet();
        result.addChangeListener(listener);
        check("closed: the JAR", !result.preferSources());
        check("its sources are known", result.getRoots().length == 1
                && SourceForBinaryQuery.findSourceRoots(url).getRoots().length == 1);
        OpenProjects.getDefault().open(new Project[] {project}, false);
        try {
            check("open: the sources", waitFor(result::preferSources) && changes.get() == 1);
        } finally {
            OpenProjects.getDefault().close(new Project[] {project});
        }
        check("closed again: the JAR", waitFor(() -> !result.preferSources()) && changes.get() == 2);
        return true;
    }

    /** A class written while the project was closed: the folder is taken as it is at first, then compared. */
    Boolean changesMadeOutsideAreFound() throws Exception {
        check("the start of this IDE is over", eventually(() -> System.getProperty(NO_SCAN) == null));
        Path dir = Files.createTempDirectory("faststart").toRealPath();
        library(dir);
        Project project = ProjectManager.getDefault().findProject(FileUtil.toFileObject(FileUtil.normalizeFile(dir.toFile())));
        Project[] projects = {project};
        OpenProjects.getDefault().open(projects, false);
        try {
            check("indexed", eventually(() -> isIndexed(dir, "Lib")));
            OpenProjects.getDefault().close(projects);
            quiet(); // the index forgets the folder
            Files.writeString(dir.resolve("src/lib/Added.java"), "package lib;\npublic class Added {\n}\n");
            FastStart.install();
            OpenProjects.getDefault().open(projects, false);
            quiet();
            check("at once: what the index had", isIndexed(dir, "Lib") && !isIndexed(dir, "Added"));
            AtomicInteger later = new AtomicInteger();
            FastStart.uiReady(later::incrementAndGet);
            check("then the new class", eventually(() -> isIndexed(dir, "Added")) && later.get() == 1);
        } finally {
            OpenProjects.getDefault().close(projects);
        }
        return true;
    }

    private static boolean isIndexed(Path dir, String type) {
        FileObject src = FileUtil.toFileObject(FileUtil.normalizeFile(dir.resolve("src").toFile()));
        ClasspathInfo info = ClasspathInfo.create(src);
        return !info.getClassIndex().getDeclaredTypes(type, ClassIndex.NameKind.SIMPLE_NAME,
                EnumSet.of(ClassIndex.SearchScope.SOURCE)).isEmpty();
    }

    private static void quiet() throws Exception {
        for (int i = 0; i < 3; i++) {
            Thread.sleep(1000);
            if (IndexingManager.getDefault().isIndexing()) {
                i = -1;
            }
        }
    }

    private static boolean eventually(Callable<Boolean> ready) throws Exception {
        for (int i = 0; i < 240; i++) {
            if (ready.call()) {
                return true;
            }
            Thread.sleep(500);
        }
        return false;
    }

    /** NetBeans' own task is out of the start, and still there for LanguagesAtStart. */
    Boolean languagesAreWrittenOnlyWhenNeeded() {
        check("task", FileUtil.getConfigObject("VSCodeLook/NetBeans/TextMateLanguages.instance", Runnable.class) != null);
        check("start", Lookups.forPath("Modules/Start").lookupAll(Runnable.class).stream()
                .noneMatch(r -> r.getClass().getName().startsWith("org.netbeans.modules.lsp.client.options.")));
        return true;
    }

    private static void check(String what, boolean ok) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }

    /** An Ant project with one class and its JAR. */
    private static Path library(Path dir) throws Exception {
        Files.createDirectories(dir.resolve("nbproject"));
        Files.createDirectories(dir.resolve("src/lib"));
        Files.createDirectories(dir.resolve("dist"));
        Files.writeString(dir.resolve("src/lib/Lib.java"), "package lib;\npublic class Lib {\n}\n");
        Files.writeString(dir.resolve("nbproject/project.xml"), """
                <?xml version="1.0" encoding="UTF-8"?>
                <project xmlns="http://www.netbeans.org/ns/project/1">
                    <type>org.netbeans.modules.java.j2seproject</type>
                    <configuration>
                        <data xmlns="http://www.netbeans.org/ns/j2se-project/3">
                            <name>faststart</name>
                            <source-roots><root id="src.dir"/></source-roots>
                            <test-roots/>
                        </data>
                    </configuration>
                </project>
                """);
        Files.writeString(dir.resolve("nbproject/project.properties"), """
                src.dir=src
                build.dir=build
                build.classes.dir=${build.dir}/classes
                dist.dir=dist
                dist.jar=${dist.dir}/lib.jar
                javac.classpath=
                run.classpath=${build.classes.dir}
                javac.source=17
                javac.target=17
                platform.active=default_platform
                """);
        Path jar = dir.resolve("dist/lib.jar");
        try (OutputStream out = Files.newOutputStream(jar); JarOutputStream zip = new JarOutputStream(out)) {
            zip.putNextEntry(new JarEntry("lib/readme.txt"));
        }
        return jar;
    }
}
