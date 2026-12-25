package io.github.chris2011.netbeans.plugins.vscodelook.terminal;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;

import com.jediterm.core.util.TermSize;
import com.jediterm.terminal.DefaultTerminalCopyPasteHandler;
import com.jediterm.terminal.HyperlinkStyle;
import com.jediterm.terminal.ProcessTtyConnector;
import com.jediterm.terminal.TerminalCopyPasteHandler;
import com.jediterm.terminal.TerminalColor;
import com.jediterm.terminal.TextStyle;
import com.jediterm.terminal.model.CharBuffer;
import com.jediterm.terminal.model.JediTerminal;
import com.jediterm.terminal.model.LinesStorage;
import com.jediterm.terminal.model.TerminalLine;
import com.jediterm.terminal.model.TerminalTextBuffer;
import com.jediterm.terminal.model.hyperlinks.LinkInfo;
import com.jediterm.terminal.ui.JediTermWidget;
import com.jediterm.terminal.ui.TerminalAction;
import com.jediterm.terminal.ui.TerminalActionPresentation;
import com.jediterm.terminal.util.CharUtils;
import com.jediterm.terminal.ui.settings.DefaultSettingsProvider;
import com.pty4j.PtyProcess;
import com.pty4j.PtyProcessBuilder;
import com.pty4j.WinSize;
import java.awt.Color;
import java.awt.Font;
import java.awt.Point;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import javax.swing.text.AttributeSet;
import javax.swing.text.StyleConstants;
import org.netbeans.api.editor.mimelookup.MimeLookup;
import org.netbeans.api.editor.mimelookup.MimePath;
import org.netbeans.api.editor.settings.FontColorSettings;
import org.openide.util.Utilities;

/**
 * One terminal: a shell in a pseudo terminal (pty4j) shown by JediTerm (SPEC.md 2c).
 * Colors follow the FlatLaf theme (light and dark), the font is the editor font.
 */
public final class TerminalSession {

    /** Creates sessions; tests replace it to run the UI without real shells. */
    public interface Factory {
        TerminalSession start(TerminalProfiles.Profile profile, File cwd) throws IOException;
    }

    static Factory factory = TerminalSession::startShell;
    /** The clipboard of new terminals; tests keep the user's as it is. */
    static java.util.function.Supplier<TerminalCopyPasteHandler> clipboard = DefaultTerminalCopyPasteHandler::new;

    public final TerminalProfiles.Profile profile;
    public final File cwd;
    public final JComponent component;
    private final Runnable stop;
    private final java.util.function.Supplier<String> screen;
    private final java.util.function.Consumer<String> input;
    /** What the user sees before the shell: the project or folder it was opened in, or the name given to it. */
    public String title;
    /** The shell in use now: the profile's, or one started inside it ({@link #updateShell}). */
    private volatile String shell;
    /** Programs running in the terminal, the innermost last (file names). */
    java.util.function.Supplier<List<String>> programs = List::of;
    /** The last lines of output, for the next start. */
    java.util.function.Supplier<List<String>> text = List::of;
    /** Puts lines of the last session above the screen. */
    java.util.function.Consumer<List<String>> past = lines -> { };

    TerminalSession(TerminalProfiles.Profile profile, File cwd, JComponent component, Runnable stop,
            java.util.function.Supplier<String> screen, java.util.function.Consumer<String> input) {
        this.profile = profile;
        this.cwd = cwd;
        this.component = component;
        this.stop = stop;
        this.screen = screen;
        this.input = input;
        this.title = cwd == null || cwd.getName().isEmpty() ? profile.name : cwd.getName();
        this.shell = profile.name;
    }

    /** Option: the shell is named behind the project. */
    static final String SHELL_IN_NAME = "terminal.shellInName";

    /** "vscode-look (PowerShell)". */
    public String label() {
        return io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings.prefs().getBoolean(SHELL_IN_NAME, true)
                ? title + " (" + shell + ")" : title;
    }

    private static final Map<String, String> SHELLS = Map.ofEntries(Map.entry("cmd", TerminalProfiles.CMD),
            Map.entry("powershell", "Windows PowerShell"), Map.entry("pwsh", "PowerShell"), Map.entry("bash", "bash"),
            Map.entry("zsh", "zsh"), Map.entry("fish", "fish"), Map.entry("nu", "nu"), Map.entry("wsl", "WSL"),
            Map.entry("ssh", "SSH"));

    /** Looks which shell is in use (pwsh started in cmd, ...); true when it changed. Not on the EDT. */
    boolean updateShell() {
        String now = profile.name;
        List<String> running;
        try {
            running = programs.get();
        } catch (RuntimeException ex) { // the system does not tell, or the process is gone
            return false;
        }
        String own = profile.command == null ? "" : program(profile.command.get(0));
        for (String p : running.subList(Math.min(1, running.size()), running.size())) { // the first is the profile's own
            String name = program(p);
            if (SHELLS.containsKey(name) && !name.equals(own)) {
                now = SHELLS.get(name);
            } else if (name.equals(own)) {
                now = profile.name; // Git Bash starts bash once more
            }
        }
        boolean changed = !now.equals(shell);
        shell = now;
        return changed;
    }

    private static String program(String path) {
        return path.substring(Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\')) + 1)
                .toLowerCase(java.util.Locale.ROOT).replaceFirst("\\.exe$", "");
    }

    /** {@code process} and what runs in it, down the newest child of each. */
    private static List<String> programs(ProcessHandle process) {
        List<String> out = new java.util.ArrayList<>();
        java.util.Comparator<ProcessHandle> newest = java.util.Comparator.comparing(
                h -> h.info().startInstant().orElse(java.time.Instant.EPOCH));
        for (ProcessHandle h = process; h != null && out.size() < 10; h = h.children().max(newest).orElse(null)) {
            out.add(h.info().command().orElse(""));
        }
        return out;
    }

    /** Process ID of the shell; -1 when it does not run (tests). */
    public long pid = -1;
    public final java.time.Instant started = java.time.Instant.now();
    /** What the terminal puts into the environment of the shell: the profile's and its own, in that order. */
    public Map<String, String> contributions = Map.of();
    /** The shell sent prompt marks (VS Code's OSC 633 or FinalTerm's OSC 133): shell integration. */
    public volatile boolean shellIntegration;
    /** The shell and what runs in it, newest child each, as "PID command". */
    public java.util.function.Supplier<List<String>> processes = List::of;

    /** The command that started the shell, arguments with spaces quoted. */
    public String commandLine() {
        return profile.command == null ? "" : commandLine(profile.command);
    }

    static String commandLine(List<String> command) {
        StringBuilder out = new StringBuilder();
        for (String part : command) {
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(part.isEmpty() || part.contains(" ") ? '"' + part + '"' : part);
        }
        return out.toString();
    }

    /** {@code process} and what runs in it, down the newest child of each, with their PIDs. */
    private static List<String> processes(ProcessHandle process) {
        List<String> out = new java.util.ArrayList<>();
        java.util.Comparator<ProcessHandle> newest = java.util.Comparator.comparing(
                h -> h.info().startInstant().orElse(java.time.Instant.EPOCH));
        for (ProcessHandle h = process; h != null && out.size() < 10; h = h.children().max(newest).orElse(null)) {
            out.add(h.pid() + " " + h.info().command().orElse("?"));
        }
        return out;
    }

    /** Visible screen text (tests, E2E). */
    public String screenText() {
        return screen.get();
    }

    /** Process state for diagnostics. */
    public java.util.function.Supplier<String> state = () -> "";

    public String state() {
        return state.get();
    }

    /** Types into the shell, as if from the keyboard. */
    public void send(String text) {
        input.accept(text);
    }

    void close() {
        stop.run();
    }

    /** JediTerm's terminal, which takes another theme or zoom of the IDE. */
    private static final class Screen extends JediTermWidget {
        Screen() {
            super(120, 30, new ThemeSettings());
        }

        @Override
        protected com.jediterm.terminal.ui.TerminalPanel createTerminalPanel(
                com.jediterm.terminal.ui.settings.SettingsProvider settings, com.jediterm.terminal.model.StyleState style,
                com.jediterm.terminal.model.TerminalTextBuffer text) {
            return new Cells(settings, text, style);
        }

        @Override
        protected JediTerminal createTerminal(com.jediterm.terminal.TerminalDisplay display, TerminalTextBuffer buffer,
                com.jediterm.terminal.model.StyleState style) {
            return new JediTerminal(display, buffer, style) {
                /** A text with an address behind it (OSC 8): its cells know the address. */
                @Override
                public void setLinkUriStarted(String uri) {
                    style.setCurrent(new HyperlinkStyle(style.getCurrent(), new Address(uri)));
                }

                /**
                 * JediTerm fills a screen with room left from the lines above it, ConPTY does not and goes on writing where
                 * it was: over them. So they stay above.
                 * shortcut: they are not wrapped anew then, a longer line is cut until the terminal is wide enough.
                 */
                @Override
                public void resize(TermSize size, com.jediterm.terminal.RequestOrigin origin) {
                    buffer.lock();
                    try {
                        java.util.ArrayDeque<TerminalLine> above = new java.util.ArrayDeque<>();
                        LinesStorage screen = buffer.getScreenLinesStorage();
                        if (TerminalProfiles.isWindows() && !buffer.isUsingAlternateBuffer()
                                && (screen.getSize() < buffer.getHeight() || screen.get(screen.getSize() - 1).isNulOrEmpty())) {
                            while (buffer.getHistoryLinesCount() > 0) {
                                above.push(buffer.getHistoryLinesStorage().removeFromTop());
                            }
                        }
                        super.resize(size, origin);
                        above.forEach(buffer.getHistoryLinesStorage()::addToTop); // the last one first
                    } finally {
                        buffer.unlock();
                    }
                }
            };
        }

        void look() { // the same color behind the cells and around them
            setBackground(ThemeSettings.background());
            getTerminalPanel().setBackground(ThemeSettings.background());
            ((Cells) getTerminalPanel()).font();
        }

        /** Opened by {@link Cells} with Ctrl, not by JediTerm with every click. */
        private static final class Address extends LinkInfo {
            final String uri;

            Address(String uri) {
                super(() -> { });
                this.uri = uri;
            }
        }

        static final class Cells extends com.jediterm.terminal.ui.TerminalPanel {
            private float size = 13f;
            private final TerminalTextBuffer text;
            /** The folder relative files are in when no prompt tells. */
            java.util.function.Supplier<File> folder = () -> null;
            /** Under the mouse: the link, the row its line starts in, and what it was found for. */
            private TerminalLinks.Link link;
            private int linkRow;
            private List<Object> linkKey;
            private Point mouse;
            private boolean pressed;

            /** The link at {@code mouse}; what was found is kept as long as text and place are the same. */
            private void findLink() {
                TerminalLinks.Link before = link;
                int row = mouse == null ? 0 : mouse.y / myCharSize.height + myClientScrollOrigin;
                int column = mouse == null ? -1 : (mouse.x - getInsetX()) / myCharSize.width;
                StringBuilder line = new StringBuilder();
                Address address = null;
                List<File> folders = new java.util.ArrayList<>();
                text.lock();
                try {
                    int top = -text.getHistoryLinesCount();
                    if (column < 0 || column >= text.getWidth() || row < top || row >= text.getHeight()) {
                        link = null;
                        linkKey = null;
                    } else {
                        TextStyle style = text.getLine(row).getStyleAt(column);
                        address = style instanceof HyperlinkStyle h && h.getLinkInfo() instanceof Address a ? a : null;
                        int first = row;
                        while (address == null && first > top && text.getLine(first - 1).isWrapped()) {
                            first--;
                        }
                        for (int r = first; r < text.getHeight(); r++) {
                            TerminalLine cells = text.getLine(r);
                            line.append(cells.getText().replace('\u0000', ' '));
                            if (address != null || !cells.isWrapped()) {
                                break;
                            }
                            line.append(" ".repeat(Math.max(0, (r - first + 1) * text.getWidth() - line.length())));
                        }
                        int at = (row - first) * text.getWidth() + column;
                        List<Object> key = List.of(line.toString(), at, first);
                        if (address != null) {
                            int from = column;
                            int to = column + 1;
                            while (from > 0 && text.getLine(row).getStyleAt(from - 1) == style) {
                                from--;
                            }
                            while (to < text.getWidth() && text.getLine(row).getStyleAt(to) == style) {
                                to++;
                            }
                            link = TerminalLinks.uri(address.uri, from, to);
                        } else if (!key.equals(linkKey)) {
                            for (int r = first; r >= top && folders.isEmpty(); r--) {
                                File prompt = TerminalLinks.promptFolder(text.getLine(r).getText().replace('\u0000', ' '));
                                if (prompt != null) {
                                    folders.add(prompt);
                                }
                            }
                            if (folder.get() != null) {
                                folders.add(folder.get());
                            }
                            link = at >= line.length() ? null : TerminalLinks.at(line.toString(), at, folders);
                        }
                        linkKey = key;
                        linkRow = first;
                    }
                } finally {
                    text.unlock();
                }
                if (!java.util.Objects.equals(before, link)) {
                    setToolTipText(link == null ? null : (Utilities.isMac() ? "Cmd" : "Ctrl") + "+Click: " + link.target());
                    repaint();
                }
            }

            TerminalLinks.Link link() {
                return link;
            }

            private static boolean follows(java.awt.event.InputEvent e) {
                return (e.getModifiersEx() & (Utilities.isMac() ? KeyEvent.META_DOWN_MASK : KeyEvent.CTRL_DOWN_MASK)) != 0;
            }

            /** After JediTerm, which has cursors of its own for the addresses programs give. */
            private void cursor(boolean follow) {
                setCursor(java.awt.Cursor.getPredefinedCursor(follow && link != null ? java.awt.Cursor.HAND_CURSOR : java.awt.Cursor.TEXT_CURSOR));
            }

            @Override
            protected void processMouseMotionEvent(MouseEvent e) {
                super.processMouseMotionEvent(e);
                mouse = e.getID() == MouseEvent.MOUSE_MOVED ? e.getPoint() : null; // not while selecting
                findLink();
                cursor(follows(e));
            }

            /** The line under the link, over the cells it is in. */
            @Override
            public void paintComponent(java.awt.Graphics g) {
                super.paintComponent(g);
                if (link == null) {
                    return;
                }
                findLink(); // new output may have moved it away
                for (int i = link == null ? 0 : link.start(); link != null && i < link.end(); ) {
                    int to = Math.min(link.end(), (i / text.getWidth() + 1) * text.getWidth());
                    int y = (linkRow + i / text.getWidth() - myClientScrollOrigin + 1) * myCharSize.height - 1;
                    g.setColor(getForeground());
                    g.drawLine(getInsetX() + i % text.getWidth() * myCharSize.width, y,
                            getInsetX() + (to - 1) % text.getWidth() * myCharSize.width + myCharSize.width - 1, y);
                    i = to;
                }
            }

            @Override
            protected TerminalCopyPasteHandler createCopyPasteHandler() {
                return clipboard.get();
            }

            /** The right button copies the selection, or pastes without one, as in VS Code; with Shift JediTerm's menu. */
            @Override
            protected void processMouseEvent(MouseEvent e) {
                if (e.getID() == MouseEvent.MOUSE_EXITED) {
                    mouse = null;
                    findLink();
                }
                if (e.getButton() == MouseEvent.BUTTON1 && (pressed || e.getID() == MouseEvent.MOUSE_PRESSED && follows(e) && link != null)) {
                    if (e.getID() == MouseEvent.MOUSE_PRESSED) {
                        pressed = true;
                    } else if (e.getID() == MouseEvent.MOUSE_RELEASED) {
                        pressed = false;
                        mouse = e.getPoint();
                        findLink();
                        if (link != null) {
                            link.open();
                        }
                    }
                    return; // not for the program in the terminal, and no selection
                }
                if (e.getButton() != MouseEvent.BUTTON3 || e.isShiftDown() || isRemoteMouseAction(e)) {
                    super.processMouseEvent(e);
                } else if (e.getID() == MouseEvent.MOUSE_RELEASED) {
                    requestFocusInWindow();
                    if (getSelection() == null) {
                        act(new ThemeSettings().getPasteActionPresentation().getName(), null);
                    } else {
                        copySelection();
                    }
                }
            }

            /** The key that copied, until it is released: held down it must not reach the shell either. */
            private int copied;

            /** With a selection, Ctrl+C and Enter copy it and take it away, and the shell gets neither. */
            @Override
            public void processKeyEvent(KeyEvent e) {
                cursor(follows(e)); // Ctrl while the mouse rests on a link
                if (e.getID() == KeyEvent.KEY_PRESSED && e.getKeyCode() != copied) {
                    int held = e.getModifiersEx();
                    boolean copy = getSelection() != null && (e.getKeyCode() == KeyEvent.VK_C && held == KeyEvent.CTRL_DOWN_MASK
                            || e.getKeyCode() == KeyEvent.VK_ENTER && held == 0);
                    copied = copy ? e.getKeyCode() : 0;
                    if (copy) {
                        copySelection();
                    }
                }
                if (copied == 0) {
                    super.processKeyEvent(e);
                    return;
                }
                if (e.getID() == KeyEvent.KEY_RELEASED && e.getKeyCode() == copied) {
                    copied = 0;
                }
                e.consume();
            }

            /** With this key JediTerm takes the selection away afterwards. */
            private void copySelection() {
                act(new ThemeSettings().getCopyActionPresentation().getName(), new KeyEvent(this, KeyEvent.KEY_PRESSED, 0,
                        KeyEvent.CTRL_DOWN_MASK, KeyEvent.VK_C, KeyEvent.CHAR_UNDEFINED));
            }

            private void act(String name, KeyEvent key) {
                for (TerminalAction a : getActions()) {
                    if (name.equals(a.getName())) {
                        a.actionPerformed(key);
                    }
                }
            }

            Cells(com.jediterm.terminal.ui.settings.SettingsProvider settings, com.jediterm.terminal.model.TerminalTextBuffer text,
                    com.jediterm.terminal.model.StyleState style) {
                super(settings, text, style);
                this.text = text;
            }

            void font() {
                float now = ThemeSettings.size();
                if (now != size) {
                    size = now;
                    reinitFontAndResize();
                }
            }
        }
    }

    /** Starts the profile's shell in {@code cwd} with a real pseudo terminal. */
    static TerminalSession startShell(TerminalProfiles.Profile profile, File cwd) throws IOException {
        Map<String, String> env = new HashMap<>(System.getenv());
        Map<String, String> ours = new java.util.LinkedHashMap<>(profile.env);
        ours.put("TERM", "xterm-256color");
        ours.put("TERM_PROGRAM", "netbeans-vscode-look");
        env.putAll(ours);
        File dir = cwd != null && cwd.isDirectory() ? cwd : new File(System.getProperty("user.home"));
        PtyProcess process = new PtyProcessBuilder(profile.command.toArray(new String[0]))
                .setDirectory(dir.getAbsolutePath())
                .setEnvironment(env)
                .setInitialColumns(120)
                .setInitialRows(30)
                .setConsole(false)
                .setUseWinConPty(true)
                .start();
        Connector connector = new Connector(process, profile.name);
        Screen widget = new Screen();
        io.github.chris2011.netbeans.plugins.vscodelook.theme.LookRefresh.with(widget, widget::look);
        // the text cursor over the terminal
        widget.getTerminalPanel().setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.TEXT_CURSOR));
        ((Screen.Cells) widget.getTerminalPanel()).folder = () -> folder(process.pid(), dir);
        widget.setTtyConnector(connector);
        widget.start();
        TerminalSession session = new TerminalSession(profile, dir, widget, () -> {
            widget.close();
            process.destroy();
        }, () -> widget.getTerminalTextBuffer().getScreenLines(), text -> {
            try {
                connector.write(text);
            } catch (IOException ex) {
                throw new java.io.UncheckedIOException(ex); // the shell has exited
            }
        });
        session.programs = () -> ProcessHandle.of(process.pid()).map(TerminalSession::programs).orElse(List.of());
        session.text = () -> text(widget.getTerminalTextBuffer());
        session.past = lines -> past(widget.getTerminalTextBuffer(), lines);
        session.pid = process.pid();
        session.contributions = java.util.Collections.unmodifiableMap(ours);
        session.processes = () -> ProcessHandle.of(process.pid()).map(TerminalSession::processes).orElse(List.of());
        connector.marked = () -> session.shellIntegration = true;
        session.state = () -> {
            try {
                return "alive=" + process.isAlive() + " " + process.getClass().getSimpleName() + " size=" + process.getWinSize()
                        + " running=" + widget.isSessionRunning() + " resizes=" + connector.resizes;
            } catch (IOException | RuntimeException ex) {
                return "alive=" + process.isAlive() + " " + ex;
            }
        };
        return session;
    }

    /** The folder the shell is in where the system tells (Linux), else the one it started in. */
    private static File folder(long pid, File started) {
        try {
            return java.nio.file.Files.readSymbolicLink(java.nio.file.Path.of("/proc/" + pid + "/cwd")).toFile();
        } catch (IOException | RuntimeException ex) {
            return started;
        }
    }

    /** Lines kept over a restart, as many as VS Code. */
    private static final int KEPT = 100;

    /** The last lines, without colors; a line that goes on in the next row is one. */
    private static List<String> text(TerminalTextBuffer buffer) {
        List<String> out = new java.util.ArrayList<>();
        buffer.lock();
        try {
            boolean wrapped = false;
            for (LinesStorage rows : List.of(buffer.getHistoryLinesStorage(), buffer.getScreenLinesStorage())) {
                for (TerminalLine row : rows) {
                    String t = row.getText().replace('\u0000', ' ').replace(String.valueOf(CharUtils.DWC), "");
                    if (wrapped) {
                        out.add(out.remove(out.size() - 1) + t);
                    } else {
                        out.add(t);
                    }
                    wrapped = row.isWrapped();
                }
            }
        } finally {
            buffer.unlock();
        }
        out.replaceAll(String::stripTrailing);
        while (!out.isEmpty() && out.get(out.size() - 1).isEmpty()) {
            out.remove(out.size() - 1);
        }
        return new java.util.ArrayList<>(out.subList(Math.max(0, out.size() - KEPT), out.size()));
    }

    /** Above the screen, not on it: ConPTY clears the screen when it starts. */
    private static void past(TerminalTextBuffer buffer, List<String> lines) {
        if (lines.isEmpty()) {
            return;
        }
        List<String> all = new java.util.ArrayList<>(lines);
        all.add(RESTORED);
        buffer.lock();
        try {
            int width = buffer.getWidth();
            for (String line : all) {
                int from = 0;
                do {
                    int to = Math.min(line.length(), from + width);
                    TerminalLine row = new TerminalLine();
                    row.writeString(0, new CharBuffer(line.substring(from, to)), TextStyle.EMPTY);
                    row.setWrapped(to < line.length());
                    buffer.getHistoryLinesStorage().addToBottom(row);
                    from = to;
                } while (from < line.length());
            }
        } finally {
            buffer.unlock();
        }
    }

    static final String RESTORED = " *  History restored";

    /** pty4j process to JediTerm: UTF-8, resizing passed on to the pseudo terminal. */
    public static final class Connector extends ProcessTtyConnector {
        private final PtyProcess process;
        private final String name;
        /** Sizes passed to the pty, for diagnostics. */
        final java.util.List<String> resizes = new java.util.concurrent.CopyOnWriteArrayList<>();
        /** Told once when the shell sends prompt marks. */
        Runnable marked = () -> { };
        private boolean seen;
        /** The end of the last text read: a mark may come in two parts. */
        private String tail = "";

        Connector(PtyProcess process, String name) {
            super(process, StandardCharsets.UTF_8);
            this.process = process;
            this.name = name;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public boolean isConnected() {
            return process.isAlive();
        }

        @Override
        public void resize(TermSize size) {
            resizes.add(size.getColumns() + "x" + size.getRows());
            if (process.isAlive() && size.getColumns() > 0 && size.getRows() > 0) {
                process.setWinSize(new WinSize(size.getColumns(), size.getRows()));
            }
        }

        @Override
        public boolean ready() throws IOException {
            return myInputStream.available() > 0;
        }

        @Override
        public int read(char[] buf, int offset, int length) throws IOException {
            int n = super.read(buf, offset, length);
            if (n > 0 && !seen) {
                String text = tail + new String(buf, offset, n);
                if (marks(text)) {
                    seen = true;
                    marked.run();
                }
                tail = text.substring(Math.max(0, text.length() - 5));
            }
            return n;
        }

        /** Prompt marks of shell integration: OSC 633 (VS Code) or OSC 133 (FinalTerm, most prompts). */
        static boolean marks(String text) {
            return text.contains("\u001b]633;") || text.contains("\u001b]133;");
        }
    }

    /** Terminal colors and font from the IDE: panel background, theme text color, editor font. */
    public static final class ThemeSettings extends DefaultSettingsProvider {
        /** Ctrl+Shift+V everywhere; on Windows also Ctrl+V, which programs of other systems use themselves. */
        @Override
        public TerminalActionPresentation getPasteActionPresentation() {
            TerminalActionPresentation paste = super.getPasteActionPresentation();
            if (!TerminalProfiles.isWindows()) {
                return paste;
            }
            List<KeyStroke> keys = new java.util.ArrayList<>(paste.getKeyStrokes());
            keys.add(0, KeyStroke.getKeyStroke(KeyEvent.VK_V, KeyEvent.CTRL_DOWN_MASK));
            return new TerminalActionPresentation(paste.getName(), keys);
        }

        @Override
        public TerminalColor getDefaultBackground() {
            return new TerminalColor(() -> jediColor(background()));
        }

        @Override
        public TerminalColor getDefaultForeground() {
            return new TerminalColor(() -> jediColor(foreground()));
        }

        /** The style of every character without own colors; JediTerm's own default is black on white. */
        @Override
        public TextStyle getDefaultStyle() {
            return new TextStyle(getDefaultForeground(), getDefaultBackground());
        }

        /**
         * The terminal's background is the panel's: the theme key, else the look and feel's panel color. Text then has
         * no box of its own around it (light text on dark or dark on light, following the IDE).
         */
        static Color background() {
            Color c = javax.swing.UIManager.getColor("VSCodeLook.terminal.background");
            if (c == null) {
                c = javax.swing.UIManager.getColor("Panel.background");
            }
            return c != null ? c : Colors.color("Panel.background", "#181818", "#FAFAFD");
        }

        static Color foreground() {
            Color c = javax.swing.UIManager.getColor("VSCodeLook.terminal.foreground");
            if (c == null) {
                c = javax.swing.UIManager.getColor("Label.foreground");
            }
            return c != null ? c : Colors.color("Label.foreground", "#CCCCCC", "#202020");
        }

        @Override
        public TextStyle getSelectionColor() {
            return new TextStyle(getDefaultForeground(), new TerminalColor(() ->
                    jediColor(Colors.color("TextComponent.selectionBackground", "#264F78", "#BFD9F2"))));
        }

        @Override
        public Font getTerminalFont() {
            String family = "Monospaced";
            try {
                FontColorSettings fcs = MimeLookup.getLookup(MimePath.EMPTY).lookup(FontColorSettings.class);
                AttributeSet def = fcs == null ? null : fcs.getFontColors("default");
                Object f = def == null ? null : def.getAttribute(StyleConstants.FontFamily);
                if (f instanceof String) {
                    family = (String) f;
                }
            } catch (RuntimeException ex) {
                // editor settings not available: keep Monospaced
            }
            return new Font(family, Font.PLAIN, (int) getTerminalFontSize());
        }

        @Override
        public float getTerminalFontSize() {
            return size();
        }

        static float size() {
            return io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom.scale(13f);
        }

        private static com.jediterm.core.Color jediColor(Color c) {
            return new com.jediterm.core.Color(c.getRed(), c.getGreen(), c.getBlue());
        }
    }
}
