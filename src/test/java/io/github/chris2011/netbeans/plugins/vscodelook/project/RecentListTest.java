package io.github.chris2011.netbeans.plugins.vscodelook.project;

import static org.junit.Assert.assertEquals;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.io.File;
import java.nio.file.Files;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.After;
import org.junit.Test;

/** The plugin's own list of recent projects (NetBeans' is an API for friend modules only). */
public class RecentListTest {

    @After
    public void clean() {
        Settings.prefs().remove(RecentList.PREF);
    }

    private static List<String> names() {
        return RecentList.entries().stream().map(e -> e.name).collect(Collectors.toList());
    }

    @Test
    public void newestFirstOnceEachGoneFoldersLeftOutAtMostTwenty() throws Exception {
        File root = Files.createTempDirectory("recent").toFile();
        File[] dirs = new File[RecentList.MAX + 2];
        for (int i = 0; i < dirs.length; i++) {
            dirs[i] = new File(root, "p" + i);
            dirs[i].mkdirs();
        }
        RecentList.record("a", dirs[0]);
        RecentList.record("b", dirs[1]);
        RecentList.record("a again", dirs[0]);
        assertEquals(List.of("a again", "b"), names());
        dirs[1].delete();
        assertEquals("a folder that is gone is not offered", List.of("a again"), names());
        for (int i = 2; i < dirs.length; i++) {
            RecentList.record("p" + i, dirs[i]);
        }
        assertEquals(RecentList.MAX, RecentList.entries().size());
        assertEquals("p" + (dirs.length - 1), names().get(0));
    }
}
