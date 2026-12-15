package io.github.chris2011.netbeans.plugins.vscodelook.terminal;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;

import com.jediterm.core.util.TermSize;
import com.jediterm.terminal.ProcessTtyConnector;
import com.jediterm.terminal.TerminalColor;
import com.jediterm.terminal.TextStyle;
import com.jediterm.terminal.ui.JediTermWidget;
import com.jediterm.terminal.ui.settings.DefaultSettingsProvider;
import com.pty4j.PtyProcess;
import com.pty4j.PtyProcessBuilder;
import com.pty4j.WinSize;
import java.awt.Color;
import java.awt.Font;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import javax.swing.JComponent;
import javax.swing.text.AttributeSet;
import javax.swing.text.StyleConstants;
import org.netbeans.api.editor.mimelookup.MimeLookup;
import org.netbeans.api.editor.mimelookup.MimePath;
import org.netbeans.api.editor.settings.FontColorSettings;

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

    public final TerminalProfiles.Profile profile;
    public final File cwd;
    public final JComponent component;
    private final Runnable stop;
    private final java.util.function.Supplier<String> screen;
    private final java.util.function.Consumer<String> input;
    public String title;

    TerminalSession(TerminalProfiles.Profile profile, File cwd, JComponent component, Runnable stop,
            java.util.function.Supplier<String> screen, java.util.function.Consumer<String> input) {
        this.profile = profile;
        this.cwd = cwd;
        this.component = component;
        this.stop = stop;
        this.screen = screen;
        this.input = input;
        this.title = profile.name;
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

    /** Starts the profile's shell in {@code cwd} with a real pseudo terminal. */
    static TerminalSession startShell(TerminalProfiles.Profile profile, File cwd) throws IOException {
        Map<String, String> env = new HashMap<>(System.getenv());
        env.putAll(profile.env);
        env.put("TERM", "xterm-256color");
        env.put("TERM_PROGRAM", "netbeans-vscode-look");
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
        JediTermWidget widget = new JediTermWidget(120, 30, new ThemeSettings());
        // the same color behind the cells and around them; the text cursor over the terminal
        widget.setBackground(ThemeSettings.background());
        widget.getTerminalPanel().setBackground(ThemeSettings.background());
        widget.getTerminalPanel().setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.TEXT_CURSOR));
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

    /** pty4j process to JediTerm: UTF-8, resizing passed on to the pseudo terminal. */
    public static final class Connector extends ProcessTtyConnector {
        private final PtyProcess process;
        private final String name;
        /** Sizes passed to the pty, for diagnostics. */
        final java.util.List<String> resizes = new java.util.concurrent.CopyOnWriteArrayList<>();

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
    }

    /** Terminal colors and font from the IDE: panel background, theme text color, editor font. */
    public static final class ThemeSettings extends DefaultSettingsProvider {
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
            return 13f;
        }

        private static com.jediterm.core.Color jediColor(Color c) {
            return new com.jediterm.core.Color(c.getRed(), c.getGreen(), c.getBlue());
        }
    }
}
