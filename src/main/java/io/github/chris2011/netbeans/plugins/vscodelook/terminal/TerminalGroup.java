package io.github.chris2011.netbeans.plugins.vscodelook.terminal;

import java.util.ArrayList;
import java.util.List;
import static io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalPanel.*;
/** Terminals shown side by side. */
public final class TerminalGroup {
    final List<TerminalSession> sessions = new ArrayList<>();
}
