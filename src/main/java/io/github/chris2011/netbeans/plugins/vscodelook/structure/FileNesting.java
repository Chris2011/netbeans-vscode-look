package io.github.chris2011.netbeans.plugins.vscodelook.structure;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.SettingsRegistry;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.openide.filesystems.FileObject;

/**
 * Files that belong to another one are shown below it, like VS Code's file nesting: the lock file below package.json,
 * the generated CSS below the SCSS file. The rules are an option: {@code parent: child, child; parent: child}, where
 * {@code *} in the parent is {@code $1} in its children and {@code *} in a child is anything.
 */
public final class FileNesting {

    /** Option: on. */
    public static final String OPTION = "explorer.fileNesting";
    /** Option: the rules. */
    public static final String RULES = "explorer.fileNestingRules";

    public static final String DEFAULT_RULES = String.join("; ",
            "package.json: package-lock.json, npm-shrinkwrap.json, yarn.lock, pnpm-lock.yaml, pnpm-workspace.yaml, bun.lock, bun.lockb, "
                    + ".npmrc, .yarnrc*, .nvmrc, .node-version",
            "tsconfig.json: tsconfig.*.json",
            "*.component.ts: $1.component.html, $1.component.css, $1.component.scss, $1.component.sass, $1.component.less, "
                    + "$1.component.styl, $1.component.spec.ts",
            "*.ts: $1.js, $1.d.ts, $1.spec.ts, $1.test.ts",
            "*.tsx: $1.js, $1.jsx, $1.spec.tsx, $1.test.tsx, $1.module.css, $1.module.scss, $1.stories.tsx",
            "*.vue: $1.spec.ts, $1.test.ts, $1.spec.js, $1.test.js",
            "*.js: $1.js.map, $1.min.js, $1.d.ts, $1.spec.js, $1.test.js",
            "*.jsx: $1.spec.jsx, $1.test.jsx, $1.module.css, $1.module.scss",
            "*.scss: $1.css, $1.min.css", "*.sass: $1.css, $1.min.css", "*.less: $1.css, $1.min.css", "*.styl: $1.css, $1.min.css",
            "*.css: $1.css.map, $1.min.css",
            "composer.json: composer.lock, symfony.lock",
            "Cargo.toml: Cargo.lock", "go.mod: go.sum", "Gemfile: Gemfile.lock", "Pipfile: Pipfile.lock",
            "pyproject.toml: poetry.lock, uv.lock, pdm.lock", "requirements.txt: requirements-*.txt",
            "pom.xml: mvnw, mvnw.cmd",
            "build.gradle: settings.gradle, gradle.properties, gradlew, gradlew.bat",
            "build.gradle.kts: settings.gradle.kts, gradle.properties, gradlew, gradlew.bat",
            "Dockerfile: .dockerignore, Dockerfile.*, docker-compose*.yml, docker-compose*.yaml, compose*.yml, compose*.yaml",
            ".env: .env.*", ".gitignore: .gitattributes, .gitmodules", "README.md: README.*.md",
            "appsettings.json: appsettings.*.json", "*.xaml: $1.xaml.cs", "*.cshtml: $1.cshtml.cs, $1.cshtml.css",
            "*.cs: $1.Designer.cs, $1.g.cs");

    private static String rulesText;
    private static List<Rule> rules;

    private FileNesting() {
    }

    private static final class Rule {
        final Pattern parent;
        final List<String> children = new ArrayList<>();

        Rule(String parent) {
            this.parent = glob(parent);
        }
    }

    private static Pattern glob(String s) {
        return Pattern.compile(java.util.Arrays.stream(s.split("\\*", -1)).map(Pattern::quote)
                .collect(java.util.stream.Collectors.joining("(.*)")), Pattern.CASE_INSENSITIVE);
    }

    static List<Rule> parse(String text) {
        List<Rule> out = new ArrayList<>();
        for (String line : text.split("[;\n]")) {
            int colon = line.indexOf(':');
            if (colon < 1) {
                continue;
            }
            Rule r = new Rule(line.substring(0, colon).trim());
            for (String child : line.substring(colon + 1).split(",")) {
                if (!child.isBlank()) {
                    r.children.add(child.trim());
                }
            }
            out.add(r);
        }
        return out;
    }

    private static synchronized List<Rule> rules() {
        String text = SettingsRegistry.byKey(RULES).value();
        if (!text.equals(rulesText)) {
            rulesText = text;
            rules = parse(text);
        }
        return rules;
    }

    static boolean isOn() {
        return Settings.prefs().getBoolean(OPTION, true);
    }

    /** The files of one folder that are shown below another one, with that one's name; empty with the option off. */
    static Map<String, String> parents(Collection<String> names) {
        return isOn() ? parents(names, rules()) : Map.of();
    }

    static Map<String, String> parents(Collection<String> names, List<Rule> rules) {
        Map<String, String> known = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        names.forEach(n -> known.put(n, n));
        Map<String, String> out = new HashMap<>();
        for (Rule r : rules) {
            for (String parent : known.values()) {
                Matcher m = r.parent.matcher(parent);
                if (!m.matches()) {
                    continue;
                }
                for (String pattern : r.children) {
                    String child = m.groupCount() > 0 ? pattern.replace("$1", m.group(1)) : pattern;
                    if (child.indexOf('*') < 0) {
                        nest(known.get(child), parent, out);
                    } else {
                        Pattern p = glob(child);
                        known.values().stream().filter(n -> p.matcher(n).matches()).forEach(n -> nest(n, parent, out));
                    }
                }
            }
        }
        return out;
    }

    /** The first rule wins; never in a circle. */
    private static void nest(String child, String parent, Map<String, String> out) {
        if (child == null || out.containsKey(child)) {
            return;
        }
        for (String up = parent; up != null; up = out.get(up)) {
            if (up.equals(child)) {
                return;
            }
        }
        out.put(child, parent);
    }

    /** The file that {@code file} is shown below; null: none. */
    public static FileObject parentOf(FileObject file) {
        FileObject folder = file.getParent();
        if (!isOn() || folder == null) {
            return null;
        }
        List<String> names = new ArrayList<>();
        for (FileObject f : folder.getChildren()) {
            if (f.isData()) {
                names.add(f.getNameExt());
            }
        }
        String parent = parents(names).get(file.getNameExt());
        return parent == null ? null : folder.getFileObject(parent);
    }
}
