package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;

import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import java.io.File;
import java.util.List;
import org.junit.After;
import org.junit.Test;

/** Which repository the Source Control view shows (SPEC.md 2d): the remembered one, else the first. */
public class ScmRepositoriesTest {

    @After
    public void tearDown() throws Exception {
        Settings.prefs().clear();
    }

    @Test
    public void rememberedRepositoryElseFirst() {
        GitChanges.State a = new GitChanges.State(new File("/repos/a"), "main", List.of(), List.of());
        GitChanges.State b = new GitChanges.State(new File("/repos/b"), "dev", List.of(), List.of());
        assertSame(a, ScmView.selected(List.of(a, b)));
        Settings.prefs().put(ScmView.PREF_SELECTED, b.root.getPath());
        assertSame(b, ScmView.selected(List.of(a, b)));
        Settings.prefs().put(ScmView.PREF_SELECTED, new File("/repos/gone").getPath());
        assertSame("a repository that is gone falls back to the first", a, ScmView.selected(List.of(a, b)));
        assertNull(ScmView.selected(List.of()));
    }

    /** The view is only made again when branch, files or their letters differ. */
    @Test
    public void unchangedRepositoryIsRecognized() {
        File root = new File("/repos/a");
        java.util.function.BiFunction<String, Character, GitChanges.State> state = (branch, letter) -> new GitChanges.State(root,
                branch, List.of(), List.of(new GitChanges.Entry(new File(root, "A.java"), "A.java", letter)));
        org.junit.Assert.assertTrue(state.apply("main", 'M').sameAs(state.apply("main", 'M')));
        org.junit.Assert.assertFalse(state.apply("main", 'M').sameAs(state.apply("dev", 'M')));
        org.junit.Assert.assertFalse(state.apply("main", 'M').sameAs(state.apply("main", 'D')));
        org.junit.Assert.assertFalse(state.apply("main", 'M').sameAs(new GitChanges.State(root, "main", List.of(), List.of())));
    }
}
