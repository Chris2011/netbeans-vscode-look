package io.github.chris2011.netbeans.plugins.vscodelook.palette;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.Test;

public class FuzzyTest {

    private static int s(String q, String text) {
        return Fuzzy.score(q.toLowerCase(Locale.ROOT), text, text.toLowerCase(Locale.ROOT), null);
    }

    private static String best(String q, String... candidates) {
        Fuzzy.TopN<String> top = new Fuzzy.TopN<>(1);
        for (String c : candidates) {
            top.offer(c, s(q, c));
        }
        return top.result().get(0).value;
    }

    @Test
    public void subsequenceOrNothing() {
        assertEquals(Fuzzy.NO_MATCH, s("xyz", "ActivityBar.java"));
        assertEquals(Fuzzy.NO_MATCH, s("ba", "ab"));
        assertTrue(s("abj", "ActivityBar.java") > Fuzzy.NO_MATCH);
        assertEquals(0, s("", "anything"));
    }

    @Test
    public void wordStartsAndCamelHumpsWin() {
        assertEquals("ActivityBar.java", best("ab", "Alphabet.java", "ActivityBar.java"));
        assertEquals("SideBar.java", best("sb", "Subscribe.java", "SideBar.java"));
        assertEquals("pom.xml", best("pom", "component.xml", "pom.xml"));
        assertEquals("Edit: Copy", best("copy", "Edit: Find Occurrences of Python", "Edit: Copy"));
        assertEquals("open project", best("op", "group", "open project"));
    }

    @Test
    public void consecutiveCharactersWin() {
        assertTrue(s("bar", "ActivityBar.java") > s("bar", "b_a_r.txt"));
    }

    @Test
    public void positionsMarkTheChosenCharacters() {
        int[] pos = new int[2];
        Fuzzy.score("ab", "ActivityBar", "activitybar", pos);
        assertArrayEquals(new int[] {0, 8}, pos);
    }

    @Test
    public void topNKeepsTheBestInOrder() {
        Fuzzy.TopN<String> top = new Fuzzy.TopN<>(2);
        top.offer("c", 1);
        top.offer("a", 9);
        top.offer("x", Fuzzy.NO_MATCH);
        top.offer("b", 5);
        assertEquals("a", top.result().get(0).value);
        assertEquals("b", top.result().get(1).value);
        assertEquals(2, top.result().size());
    }

    /** SPEC 2b: well under 50 ms for 200,000 paths (measured after a warm-up, best of five runs). */
    @Test
    public void fastEnoughForBigProjects() {
        List<String> paths = new ArrayList<>();
        for (int i = 0; i < 200_000; i++) {
            paths.add("project-" + (i % 40) + "/src/main/java/org/example/module" + (i % 300)
                    + "/sub/ClassNumber" + i + (i % 3 == 0 ? "Service.java" : "Controller.java"));
        }
        String[] lower = paths.stream().map(p -> p.toLowerCase(Locale.ROOT)).toArray(String[]::new);
        long best = Long.MAX_VALUE;
        for (int run = 0; run < 6; run++) {
            long t0 = System.nanoTime();
            Fuzzy.TopN<Integer> top = new Fuzzy.TopN<>(60);
            for (int i = 0; i < lower.length; i++) {
                top.offer(i, Fuzzy.score("cn42sj", paths.get(i), lower[i], null));
            }
            long ms = (System.nanoTime() - t0) / 1_000_000;
            if (run > 0) {
                best = Math.min(best, ms);
            }
            assertTrue(top.result().size() > 0);
        }
        assertTrue("took " + best + " ms", best < 50);
    }
}
