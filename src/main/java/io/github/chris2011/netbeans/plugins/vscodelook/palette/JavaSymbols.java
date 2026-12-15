package io.github.chris2011.netbeans.plugins.vscodelook.palette;

import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import javax.lang.model.element.TypeElement;
import org.netbeans.api.java.classpath.ClassPath;
import org.netbeans.api.java.classpath.GlobalPathRegistry;
import org.netbeans.api.java.source.ClassIndex;
import org.netbeans.api.java.source.ClasspathInfo;
import org.netbeans.api.java.source.ElementHandle;
import org.netbeans.api.java.source.ui.ElementOpen;
import org.netbeans.spi.java.classpath.support.ClassPathSupport;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;

/** '#' Java types and members of the open projects, from the Java index (SPEC.md 2b). */
public final class JavaSymbols {

    private JavaSymbols() {
    }

    /** Index over the sources of the projects of the palette's window. */
    static ClasspathInfo sources() {
        ProjectScope scope = Palette.scope();
        List<FileObject> roots = new ArrayList<>();
        for (ClassPath cp : GlobalPathRegistry.getDefault().getPaths(ClassPath.SOURCE)) {
            for (FileObject root : cp.getRoots()) {
                if (scope.contains(FileUtil.toFile(root))) {
                    roots.add(root);
                }
            }
        }
        return ClasspathInfo.create(ClassPath.EMPTY, ClassPath.EMPTY,
                ClassPathSupport.createClassPath(roots.toArray(new FileObject[0])));
    }

    /** "AB" or "ActBar" match camel humps (ActivityBar); lower case matches a case-insensitive prefix. */
    static ClassIndex.NameKind kind(String query) {
        return query.chars().anyMatch(Character::isUpperCase) ? ClassIndex.NameKind.CAMEL_CASE
                : ClassIndex.NameKind.CASE_INSENSITIVE_PREFIX;
    }

    public static final class Types implements PaletteItem.Provider {
        @Override
        public String group() {
            return "Java Types";
        }

        @Override
        public char prefix() {
            return '#';
        }

        @Override
        public boolean everywhere() {
            return true;
        }

        @Override
        public List<PaletteItem> search(String query, int limit, BooleanSupplier cancelled) {
            String q = query.trim();
            if (q.isEmpty()) {
                return List.of();
            }
            ClasspathInfo cp = sources();
            String ql = q.toLowerCase(Locale.ROOT);
            Fuzzy.TopN<ElementHandle<TypeElement>> top = new Fuzzy.TopN<>(limit);
            for (ElementHandle<TypeElement> h : cp.getClassIndex().getDeclaredTypes(q, kind(q),
                    EnumSet.of(ClassIndex.SearchScope.SOURCE))) {
                if (cancelled.getAsBoolean()) {
                    return List.of();
                }
                String simple = simpleName(h.getQualifiedName());
                int score = Fuzzy.score(ql, simple, simple.toLowerCase(Locale.ROOT), null);
                top.offer(h, score == Fuzzy.NO_MATCH ? 0 : score);
            }
            List<PaletteItem> items = new ArrayList<>();
            for (Fuzzy.Scored<ElementHandle<TypeElement>> hit : top.result()) {
                ElementHandle<TypeElement> h = hit.value;
                String fqn = h.getQualifiedName();
                String simple = simpleName(fqn);
                int[] pos = new int[ql.length()];
                if (Fuzzy.score(ql, simple, simple.toLowerCase(Locale.ROOT), pos) == Fuzzy.NO_MATCH) {
                    pos = null;
                }
                items.add(new PaletteItem(group(), simple, fqn.substring(0, Math.max(0, fqn.length() - simple.length() - 1)),
                        h.getKind().name().toLowerCase(Locale.ROOT), hit.score, pos, List.of(
                        new PaletteItem.Action("Open", () -> ElementOpen.open(cp, h)),
                        new PaletteItem.Action("Copy Qualified Name", () -> PaletteProviders.copy(fqn))))
                        .icon(org.netbeans.api.java.source.ui.ElementIcons.getElementIcon(h.getKind(), java.util.Set.of())));
            }
            return items;
        }
    }

    public static final class Members implements PaletteItem.Provider {
        @Override
        public String group() {
            return "Java Symbols";
        }

        @Override
        public char prefix() {
            return '#';
        }

        @Override
        public boolean everywhere() {
            return false;
        }

        @Override
        public List<PaletteItem> search(String query, int limit, BooleanSupplier cancelled) {
            String q = query.trim();
            if (q.isEmpty()) {
                return List.of();
            }
            ClasspathInfo cp = sources();
            String ql = q.toLowerCase(Locale.ROOT);
            List<PaletteItem> items = new ArrayList<>();
            for (ClassIndex.Symbols symbols : cp.getClassIndex().getDeclaredSymbols(q, kind(q),
                    EnumSet.of(ClassIndex.SearchScope.SOURCE))) {
                if (cancelled.getAsBoolean() || items.size() >= limit) {
                    break;
                }
                ElementHandle<TypeElement> owner = symbols.getEnclosingType();
                for (String name : symbols.getSymbols()) {
                    int[] pos = new int[ql.length()];
                    int score = Fuzzy.score(ql, name, name.toLowerCase(Locale.ROOT), pos);
                    items.add(new PaletteItem(group(), name, owner.getQualifiedName(), "", score == Fuzzy.NO_MATCH ? 0 : score,
                            score == Fuzzy.NO_MATCH ? null : pos, List.of(
                            new PaletteItem.Action("Open " + simpleName(owner.getQualifiedName()), () -> ElementOpen.open(cp, owner)),
                            new PaletteItem.Action("Copy Name", () -> PaletteProviders.copy(name)))));
                }
            }
            items.sort((a, b) -> Integer.compare(b.score, a.score));
            return items.size() > limit ? items.subList(0, limit) : items;
        }
    }

    static String simpleName(String fqn) {
        int dot = Math.max(fqn.lastIndexOf('.'), fqn.lastIndexOf('$'));
        return fqn.substring(dot + 1);
    }
}
