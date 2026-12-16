package io.github.chris2011.netbeans.plugins.vscodelook.explorer;

import static org.junit.Assert.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import org.junit.Test;

public class LastTouchedTest {

    private static void file(Path root, String name, long time) throws Exception {
        Path f = root.resolve(name);
        Files.createDirectories(f.getParent());
        Files.writeString(f, "x");
        Files.setLastModifiedTime(f, FileTime.fromMillis(time));
    }

    /** The user's newest file, not what a build wrote and not the work in a repository inside. */
    @Test
    public void newestFileOfTheUser() throws Exception {
        Path root = Files.createTempDirectory("touched");
        assertEquals(0, LastTouched.newest(root.toFile()));
        file(root, "pom.xml", 1_000_000);
        file(root, "src/main/java/A.java", 3_000_000);
        file(root, "src/main/java/B.java", 2_000_000);
        file(root, "target/classes/A.class", 9_000_000);
        file(root, ".git/index", 9_000_000);
        file(root, "inner/.git/HEAD", 9_000_000);
        file(root, "inner/C.java", 9_000_000);
        assertEquals(3_000_000, LastTouched.newest(root.toFile()));
        assertEquals("the repository inside as a project of its own", 9_000_000, LastTouched.newest(root.resolve("inner").toFile()));
    }
}
