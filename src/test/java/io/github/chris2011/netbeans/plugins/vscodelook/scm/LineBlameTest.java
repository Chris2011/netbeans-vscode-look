package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** The text behind the line of the cursor, from git blame --porcelain. */
public class LineBlameTest {

    private static String porcelain(String id, String mail, long time, String summary) {
        return id + " 12 12 1\nauthor Christian Lenz\nauthor-mail <" + mail + ">\nauthor-time " + time + "\nauthor-tz +0100\n"
                + "committer Christian Lenz\nsummary " + summary + "\nfilename src/A.java\n\tint x;\n";
    }

    @Test
    public void text() {
        long now = 1_800_000_000L;
        assertEquals("Christian Lenz, 2 days ago \u2022 Fix the graph",
                LineBlame.text(porcelain("a".repeat(40), "c@example.invalid", now - 2 * 86400 - 5, "Fix the graph"), "me@example.invalid", now));
        assertEquals("You, 3 hours ago \u2022 Mine", LineBlame.text(porcelain("b".repeat(40), "Me@Example.invalid", now - 3 * 3600, "Mine"), "me@example.invalid", now));
        assertEquals("You \u2022 Uncommitted changes", LineBlame.text(porcelain("0".repeat(40), "not.committed.yet", now, "Version of A.java from A.java"), "", now));
        assertNull(LineBlame.text("", "", now));
    }

    /** From git show --shortstat --format=%P%x00%B%x00. */
    @Test
    public void card() {
        BlameCard.Details d = BlameCard.parse("p1 p2\0Fix the graph\n\nLonger text.\n\0\n\n 3 files changed, 40 insertions(+)\n");
        assertEquals(java.util.List.of("p1", "p2"), d.parents);
        assertEquals("Fix the graph\n\nLonger text.", d.message);
        assertEquals("3 files changed, 40 insertions(+)", d.changed);
        assertEquals("first commit", java.util.List.of(), BlameCard.parse("\0Start\n\0").parents);
        assertEquals(java.util.List.of("one two", "three", "", "abcdefgh", "ij"), BlameCard.wrap("one two three\n\nabcdefghij", 8, 9));
        assertEquals(java.util.List.of("a", "\u2026"), BlameCard.wrap("a\nb\nc", 8, 2));
    }

    @Test
    public void ago() {
        assertEquals("just now", LineBlame.ago(59));
        assertEquals("1 minute ago", LineBlame.ago(60));
        assertEquals("59 minutes ago", LineBlame.ago(3599));
        assertEquals("1 hour ago", LineBlame.ago(3600));
        assertEquals("1 day ago", LineBlame.ago(86400));
        assertEquals("29 days ago", LineBlame.ago(29 * 86400L));
        assertEquals("1 month ago", LineBlame.ago(30 * 86400L));
        assertEquals("11 months ago", LineBlame.ago(364 * 86400L));
        assertEquals("2 years ago", LineBlame.ago(2 * 365 * 86400L));
    }
}
