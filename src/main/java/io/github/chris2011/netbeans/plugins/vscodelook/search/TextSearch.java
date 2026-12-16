package io.github.chris2011.netbeans.plugins.vscodelook.search;

import java.nio.file.FileSystems;
import java.nio.file.PathMatcher;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** The matching rules of the Search view (SPEC.md 2.4), free of UI and file system so they can be tested. */
public final class TextSearch {

    /** One hit: 1-based line, 0-based column, the line's text and the match length. */
    public static final class Match {
        final int line;
        final int column;
        final int length;
        final String text;

        Match(int line, int column, int length, String text) {
            this.line = line;
            this.column = column;
            this.length = length;
            this.text = text;
        }
    }

    static final int MAX_FILE_SIZE = 2 * 1024 * 1024;

    private TextSearch() {
    }

    /** The pattern for the query, or {@code null} for an empty query or a broken regex. */
    static Pattern compile(String query, boolean matchCase, boolean wholeWord, boolean regex) {
        if (query == null || query.isEmpty()) {
            return null;
        }
        String body = regex ? query : Pattern.quote(query);
        if (wholeWord) {
            body = "\\b" + body + "\\b";
        }
        try {
            return Pattern.compile(body, matchCase ? 0 : Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        } catch (PatternSyntaxException ex) {
            return null;
        }
    }

    /** All hits in {@code text}, at most {@code limit}. */
    static List<Match> find(Pattern pattern, String text, int limit) {
        List<Match> hits = new ArrayList<>();
        int line = 1;
        int lineStart = 0;
        Matcher m = pattern.matcher(text);
        int scanned = 0;
        while (hits.size() < limit && m.find()) {
            if (m.end() == m.start()) { // empty match (e.g. regex "x*"): skip, VS Code shows none either
                if (m.end() >= text.length()) {
                    break;
                }
                continue;
            }
            for (int i = scanned; i < m.start(); i++) {
                if (text.charAt(i) == '\n') {
                    line++;
                    lineStart = i + 1;
                }
            }
            scanned = m.start();
            int lineEnd = text.indexOf('\n', m.start());
            String lineText = text.substring(lineStart, lineEnd < 0 ? text.length() : lineEnd).replace("\r", "");
            hits.add(new Match(line, m.start() - lineStart, m.end() - m.start(), lineText));
        }
        return hits;
    }

    /**
     * VS Code style include/exclude: comma-separated globs; a glob without '/' matches the file name at any depth.
     * An empty include list includes everything. "./project/folder" starts at the project folder named {@code project}.
     */
    static boolean included(String project, String relativePath, String includes, String excludes) {
        return (blank(includes) || matchesAny(project, relativePath, includes)) && !matchesAny(project, relativePath, excludes);
    }

    private static boolean matchesAny(String project, String path, String globs) {
        if (blank(globs)) {
            return false;
        }
        String name = path.substring(path.lastIndexOf('/') + 1);
        for (String glob : globs.split(",")) {
            String g = glob.trim();
            if (g.isEmpty()) {
                continue;
            }
            if (g.startsWith("./")) {
                if (isAt(project + "/" + path, g.substring(2))) {
                    return true;
                }
                continue;
            }
            PathMatcher matcher = FileSystems.getDefault().getPathMatcher("glob:" + g);
            if (matcher.matches(Paths.get(path)) || (!g.contains("/") && matcher.matches(Paths.get(name)))
                    || (g.endsWith("/**") || !g.contains("*")) && isUnder(path, g)) {
                return true;
            }
        }
        return false;
    }

    /** {@code path} is {@code glob} or below it; a name with brackets is taken as it is, unless there are wildcards. */
    private static boolean isAt(String path, String glob) {
        String g = glob.endsWith("/**") ? glob.substring(0, glob.length() - 3) : glob.endsWith("/")
                ? glob.substring(0, glob.length() - 1) : glob;
        if (!g.contains("*") && !g.contains("?")) {
            return (path + "/").startsWith(g + "/");
        }
        return FileSystems.getDefault().getPathMatcher("glob:" + g).matches(Paths.get(path))
                || FileSystems.getDefault().getPathMatcher("glob:" + g + "/**").matches(Paths.get(path));
    }

    /** "build" or "build/**" also cover everything below a folder named build. */
    private static boolean isUnder(String path, String glob) {
        String folder = glob.endsWith("/**") ? glob.substring(0, glob.length() - 3) : glob;
        return ("/" + path + "/").contains("/" + folder + "/");
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    /**
     * False: no match. A plain ASCII text has the same bytes in every encoding of text files (UTF-16 has NUL
     * bytes and counts as binary), so most files need no decoding. Everything else may match.
     */
    static boolean mayMatch(byte[] content, Pattern pattern) {
        boolean literal = pattern.pattern().startsWith("\\Q")
                && pattern.pattern().indexOf("\\E") == pattern.pattern().length() - 2;
        return !literal || !pattern.pattern().chars().allMatch(c -> c < 128)
                || pattern.matcher(new String(content, java.nio.charset.StandardCharsets.ISO_8859_1)).find();
    }

    /** A NUL byte in the first 8 KB means binary, as git does it. */
    static boolean looksBinary(byte[] content) {
        for (int i = 0; i < Math.min(content.length, 8192); i++) {
            if (content[i] == 0) {
                return true;
            }
        }
        return false;
    }
}
