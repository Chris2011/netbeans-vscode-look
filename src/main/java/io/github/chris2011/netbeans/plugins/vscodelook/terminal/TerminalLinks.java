package io.github.chris2011.netbeans.plugins.vscodelook.terminal;

import io.github.chris2011.netbeans.plugins.vscodelook.search.SearchView;
import java.io.File;
import java.net.MalformedURLException;
import java.net.URI;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.openide.awt.HtmlBrowser;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;

/**
 * Web addresses and files in the text of a terminal (SPEC.md 2zm). They are looked for under the mouse only, and a file is
 * one when it exists: from the folder of the prompt above or the one the terminal started in, with the line and column
 * compilers and other tools write behind it.
 */
final class TerminalLinks {

    /** Characters {@code start} to {@code end} of a line: a web address, or a file with line and column (0: none). */
    record Link(int start, int end, URI web, File file, int line, int column) {

        String target() {
            return web != null ? web.toString() : file + (line > 0 ? ":" + line : "");
        }

        void open() {
            if (web != null) {
                try {
                    HtmlBrowser.URLDisplayer.getDefault().showURL(web.toURL());
                } catch (MalformedURLException ex) {
                    // http and https only
                }
                return;
            }
            FileObject fo = FileUtil.toFileObject(FileUtil.normalizeFile(file));
            if (fo != null) {
                SearchView.open(fo, Math.max(1, line), Math.max(0, column - 1));
            }
        }
    }

    private static final Pattern WEB = Pattern.compile("https?://[^\\s\"'<>`]+", Pattern.CASE_INSENSITIVE);
    /** Python: File "x.py", line 3. */
    private static final Pattern QUOTED = Pattern.compile("([\"'`])([^\"'`]+)\\1(?:, line (\\d+))?");
    /** Without spaces; "(12,5)" only as a position. */
    private static final Pattern WORD = Pattern.compile("[^\\s\"'`<>|()\\[\\]]+(?:\\(\\d+(?:, ?\\d+)?\\))?");
    private static final Pattern DRIVE = Pattern.compile("(?<![A-Za-z0-9])[A-Za-z]:[\\\\/](?![\\\\/])");
    /** x:12:5, x:12, x(12,5), x and what a sentence puts behind it. */
    private static final Pattern POSITION = Pattern.compile("(.*?)(?::(\\d+)(?::(\\d+))?|\\((\\d+)(?:, ?(\\d+))?\\))?[:.,;!?]*");
    /** The prompts of cmd, PowerShell and Git Bash. */
    private static final Pattern PROMPT = Pattern.compile("(?:PS )?([A-Za-z]:\\\\[^>]*)>.*|\\S+@\\S+ MINGW\\d+ (/[^(]*?|~[^(]*?)(?: \\(.*)?");

    private TerminalLinks() {
    }

    /** The link at character {@code at} of a line, null without one. */
    static Link at(String line, int at, List<File> folders) {
        for (Matcher m = WEB.matcher(line); m.find();) {
            int end = end(line, m.start(), m.end());
            if (m.start() <= at && at < end) {
                Link web = uri(line.substring(m.start(), end), m.start(), end);
                if (web != null) {
                    return web;
                }
            }
        }
        for (Matcher m = QUOTED.matcher(line); m.find();) {
            if (m.start() <= at && at < m.end()) {
                Link quoted = file(m.group(2), m.start(2), folders);
                if (quoted != null) {
                    return m.group(3) == null ? quoted : new Link(quoted.start, m.end(), null, quoted.file, Integer.parseInt(m.group(3)), 0);
                }
            }
        }
        for (Matcher m = DRIVE.matcher(line); m.find() && m.start() <= at;) { // a full path may have spaces
            Matcher word = WORD.matcher(line);
            for (int words = 0, from = m.start(); words < 15 && word.find(from); words++, from = word.end()) {
                Link full = word.end() <= at ? null : file(line.substring(m.start(), word.end()), m.start(), folders);
                if (full != null && at < full.end) {
                    return full;
                }
            }
        }
        for (Matcher m = WORD.matcher(line); m.find() && m.start() <= at;) {
            Link word = at < m.end() ? file(m.group(), m.start(), folders) : null;
            if (word != null && at < word.end) {
                return word;
            }
        }
        return null;
    }

    /** Without the punctuation behind an address, and without a bracket opened before it. */
    private static int end(String line, int start, int end) {
        while (end > start) {
            char c = line.charAt(end - 1);
            int open = ")]}".indexOf(c);
            String in = line.substring(start, end);
            if (".,;:!?".indexOf(c) < 0 && (open < 0 || in.chars().filter(x -> x == c).count() <= in.chars().filter(x -> x == "([{".charAt(open)).count())) {
                break;
            }
            end--;
        }
        return end;
    }

    /** An address a program gave for its text (OSC 8) or wrote; null when it is none for a browser and no file here. */
    static Link uri(String address, int start, int end) {
        try {
            URI uri = new URI(address);
            if ("file".equalsIgnoreCase(uri.getScheme()) && uri.getPath() != null && (uri.getHost() == null || uri.getHost().equals("localhost"))) {
                File f = new File(new URI("file", null, uri.getPath(), null));
                return exists(f) ? new Link(start, end, null, f, 0, 0) : null;
            }
            return uri.getHost() != null && ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    ? new Link(start, end, uri, null, 0, 0) : null;
        } catch (java.net.URISyntaxException | IllegalArgumentException ex) {
            return null;
        }
    }

    private static Link file(String text, int start, List<File> folders) {
        Matcher m = POSITION.matcher(text);
        if (!m.matches() || m.group(1).isBlank()) {
            return null;
        }
        String path = m.group(1);
        File f = path.startsWith("file:/") ? local(path) : resolve(path, folders);
        if (f == null) {
            return null;
        }
        String line = m.group(2) != null ? m.group(2) : m.group(4);
        String column = m.group(2) != null ? m.group(3) : m.group(5);
        int end = Math.max(m.end(1), Math.max(Math.max(m.end(2), m.end(3)), m.group(4) == null ? 0 : text.indexOf(')', m.end(4)) + 1));
        return new Link(start, start + end, null, f, number(line), number(column));
    }

    private static File local(String address) {
        Link l = uri(address, 0, 0);
        return l == null ? null : l.file;
    }

    private static int number(String digits) {
        return digits == null || digits.length() > 8 ? 0 : Integer.parseInt(digits);
    }

    private static File resolve(String text, List<File> folders) {
        String path = text.replace("\u0000", "").replace(String.valueOf(com.jediterm.terminal.util.CharUtils.DWC), "");
        if (path.matches("/[A-Za-z]/.*") && TerminalProfiles.isWindows()) { // Git Bash
            path = path.charAt(1) + ":" + path.substring(2);
        } else if (path.startsWith("~/")) {
            path = System.getProperty("user.home") + path.substring(1);
        }
        File full = new File(path);
        if (full.isAbsolute()) {
            return exists(full) ? full : null;
        }
        for (File folder : folders) {
            for (String p : path.matches("[ab]/.+") ? List.of(path, path.substring(2)) : List.of(path)) { // a/ and b/: git diff
                File f = new File(folder, p);
                if (exists(f)) {
                    return f;
                }
            }
        }
        return null;
    }

    /** Never asks another computer: a text in a terminal must not make Windows sign in there. */
    private static boolean exists(File f) {
        return !f.getPath().startsWith("\\\\") && !f.getPath().startsWith("//") && f.isFile();
    }

    /** The folder a prompt shows, null when {@code line} is none or the folder is not there. */
    static File promptFolder(String line) {
        Matcher m = PROMPT.matcher(line.stripTrailing());
        if (!m.matches()) {
            return null;
        }
        String path = m.group(1) != null ? m.group(1) : m.group(2).strip().replaceFirst("^~", Matcher.quoteReplacement(System.getProperty("user.home")));
        File f = new File(path.matches("/[A-Za-z](/.*)?") ? path.charAt(1) + ":/" + path.substring(2) : path);
        return f.isDirectory() ? f : null;
    }
}
