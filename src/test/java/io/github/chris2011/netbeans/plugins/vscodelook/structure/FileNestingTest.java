package io.github.chris2011.netbeans.plugins.vscodelook.structure;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.Test;

/** Which files are shown in which. */
public class FileNestingTest {

    private static String nest(String rules, String... names) {
        return new TreeMap<>(FileNesting.parents(List.of(names), FileNesting.parse(rules))).toString();
    }

    @Test
    public void defaults() {
        String d = FileNesting.DEFAULT_RULES;
        assertEquals("{package-lock.json=package.json}", nest(d, "package.json", "package-lock.json", "other.json"));
        assertEquals("one below the other", "{a.css=a.scss, a.css.map=a.css, a.min.css=a.scss}",
                nest(d, "a.scss", "a.css", "a.css.map", "a.min.css", "b.css"));
        assertEquals("{a.css=a.sass}", nest(d, "a.sass", "a.css"));
        assertEquals("{a.css=a.styl}", nest(d, "a.styl", "a.css"));
        assertEquals("{app.component.html=app.component.ts, app.component.scss=app.component.ts, app.component.spec.ts=app.component.ts}",
                nest(d, "app.component.ts", "app.component.html", "app.component.scss", "app.component.spec.ts"));
        assertEquals("{a.d.ts=a.ts, a.js=a.ts, a.js.map=a.js}", nest(d, "a.ts", "a.js", "a.js.map", "a.d.ts"));
        assertEquals("{.env.local=.env}", nest(d, ".env", ".env.local"));
        assertEquals("{Cargo.lock=Cargo.toml}", nest(d, "Cargo.toml", "Cargo.lock"));
        assertEquals("without its file it stays", "{}", nest(d, "package-lock.json", "a.css", "a.css2"));
    }

    @Test
    public void ownRules() {
        assertEquals("{a.x=a.y}", nest("*.y: $1.x", "a.x", "a.y", "b.x"));
        assertEquals("the first rule wins, never in a circle", "{a=b}", nest("b: a; a: b", "a", "b"));
        assertEquals("not below itself", "{}", nest("*: *", "a"));
        assertEquals("any case", "{PACKAGE-LOCK.JSON=Package.json}", nest("package.json: package-lock.json", "Package.json", "PACKAGE-LOCK.JSON"));
        assertTrue("nonsense is skipped", FileNesting.parents(List.of("a"), FileNesting.parse("a; : b;;")).equals(Map.of()));
    }
}
