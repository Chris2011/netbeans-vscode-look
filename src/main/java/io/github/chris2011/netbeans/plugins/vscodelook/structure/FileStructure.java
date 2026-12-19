package io.github.chris2011.netbeans.plugins.vscodelook.structure;

import io.github.treesitter.ktreesitter.InputEncoding;
import io.github.treesitter.ktreesitter.Node;
import io.github.treesitter.ktreesitter.Parser;
import io.github.treesitter.ktreesitter.QueryCapture;
import io.github.treesitter.ktreesitter.QueryMatch;
import io.github.treesitter.ktreesitter.Tree;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.text.BadLocationException;
import javax.swing.text.Document;
import org.netbeans.api.editor.mimelookup.MimeLookup;
import org.netbeans.api.lsp.StructureElement;
import org.netbeans.api.queries.FileEncodingQuery;
import org.netbeans.spi.lsp.StructureProvider;
import org.openide.cookies.EditorCookie;
import org.openide.filesystems.FileObject;
import org.openide.loaders.DataObject;

/**
 * The classes, functions, keys, ... of a file. Tree-sitter reads every language it has a grammar for, the same way for
 * all; for other file types NetBeans' public {@link StructureProvider} is asked, where a module has one.
 */
final class FileStructure {

    private static final Logger LOG = Logger.getLogger(FileStructure.class.getName());
    /** Larger files are data. */
    private static final long MAX_SIZE = 2_000_000;
    private static final int MAX_DETAIL = 120;
    private static final int MAX_NAME = 80;

    private static final Map<String, Boolean> PROVIDED = new ConcurrentHashMap<>();

    private FileStructure() {
    }

    /** Whether a file can have symbols; does not read it. */
    static boolean canRead(FileObject file) {
        if (!file.isData() || file.getSize() > MAX_SIZE) {
            return false;
        }
        return Grammars.of(file.getNameExt()) != null || PROVIDED.computeIfAbsent(file.getMIMEType(),
                mime -> MimeLookup.getLookup(mime).lookup(StructureProvider.class) != null);
    }

    /** Reads the symbols, with the changes not saved yet. Not on the EDT. */
    static List<Symbol> read(FileObject file) {
        try {
            String grammar = Grammars.of(file.getNameExt());
            if (grammar != null && Grammars.load(grammar) != null) {
                return parse(text(file), grammar);
            }
            return provided(file);
        } catch (IOException ex) {
            LOG.log(Level.INFO, "Structure of " + file.getPath(), ex);
            return List.of();
        }
    }

    private static String text(FileObject file) throws IOException {
        DataObject d = DataObject.find(file);
        // without changes the file is newer, if any: an editor reads it again some time after somebody else wrote it
        EditorCookie editor = d.isModified() ? d.getLookup().lookup(EditorCookie.class) : null;
        Document doc = editor == null ? null : editor.getDocument();
        if (doc == null) { // a document has \n only: the same offsets
            return file.asText(FileEncodingQuery.getEncoding(file).name()).replace("\r\n", "\n").replace('\r', '\n');
        }
        String[] out = {""};
        doc.render(() -> {
            try {
                out[0] = doc.getText(0, doc.getLength());
            } catch (BadLocationException ex) {
                LOG.log(Level.FINE, null, ex);
            }
        });
        return out[0];
    }

    // ---- tree-sitter ----------------------------------------------------------------------------------

    static List<Symbol> parse(String text, String grammar) {
        List<Symbol> flat = new ArrayList<>();
        collect(text, grammar, 0, flat);
        return Symbol.nest(flat);
    }

    /** One definition as the best pattern sees it, by the place of its name: "int x, y" has two. */
    private static final class Found {
        int pattern = Integer.MAX_VALUE;
        final Map<Integer, Symbol> symbols = new HashMap<>();
    }

    /** {@code shift}: where {@code text} starts in the file (a script in HTML). */
    private static void collect(String text, String grammar, int shift, List<Symbol> out) {
        Grammars.Grammar g = Grammars.load(grammar);
        if (g == null) {
            return;
        }
        Map<List<Integer>, Found> found = new HashMap<>(); // by start and end
        Tree tree = new Parser(g.language).parse(text, InputEncoding.UTF_16LE, null);
        for (Iterator<QueryMatch> it = g.query.exec(tree.getRootNode()).matches().iterator(); it.hasNext();) {
            QueryMatch m = it.next();
            Node definition = null;
            SymbolKind kind = null;
            StringBuilder name = new StringBuilder();
            int nameAt = -1;
            String params = "";
            String returns = "";
            String id = "";
            for (QueryCapture c : m.getCaptures()) {
                String capture = c.name();
                SymbolKind k = SymbolKind.of(capture);
                if (k != null) {
                    kind = k;
                    definition = c.node();
                } else if (capture.startsWith("inject.")) {
                    collect(part(text, c.node()), capture.substring(7), shift + c.node().getStartByte() / 2, out);
                } else if (capture.equals("name")) {
                    name.append(name.length() == 0 ? "" : " ").append(line(part(text, c.node())));
                    nameAt = nameAt < 0 ? c.node().getStartByte() / 2 : nameAt;
                } else if (capture.equals("params")) {
                    params = line(part(text, c.node()));
                } else if (capture.equals("returns")) {
                    returns = line(part(text, c.node())).replaceFirst("^(:|->)\\s*", "");
                } else if (capture.equals("id")) {
                    id = "#" + line(part(text, c.node()));
                }
            }
            if (definition == null) {
                continue;
            }
            int start = definition.getStartByte() / 2;
            if (nameAt < 0) { // without a name: how it begins
                nameAt = start;
                name.append(line(part(text, definition).split("[{\n]", 2)[0]));
            }
            int end = definition.getEndByte() / 2;
            Found f = found.computeIfAbsent(List.of(start, end), k -> new Found());
            if (m.getPatternIndex() < f.pattern) { // the first pattern in the query is the best
                f.pattern = m.getPatternIndex();
                f.symbols.clear();
            }
            if (m.getPatternIndex() == f.pattern) {
                String detail = id + (params.isEmpty() || params.startsWith("(") || params.startsWith("[") || params.startsWith("|")
                        ? params : "(" + params + ")") + (returns.isEmpty() ? "" : " : " + returns);
                f.symbols.put(nameAt, new Symbol(kind, cut(unquote(name.toString()), MAX_NAME), cut(detail, MAX_DETAIL),
                        shift + nameAt, shift + start, shift + end));
            }
        }
        found.values().forEach(f -> out.addAll(f.symbols.values()));
    }

    private static String part(String text, Node n) {
        return text.substring(Math.min(text.length(), n.getStartByte() / 2), Math.min(text.length(), n.getEndByte() / 2));
    }

    private static String line(String s) {
        return s.strip().replaceAll("\\s+", " ");
    }

    private static String unquote(String s) {
        return s.length() > 2 && (s.charAt(0) == '"' || s.charAt(0) == '\'') && s.indexOf(s.charAt(0), 1) == s.length() - 1
                ? s.substring(1, s.length() - 1) : s;
    }

    private static String cut(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "\u2026";
    }

    // ---- NetBeans' public API ---------------------------------------------------------------------------

    static List<Symbol> provided(FileObject file) throws IOException {
        EditorCookie editor = DataObject.find(file).getLookup().lookup(EditorCookie.class);
        if (editor == null) {
            return List.of();
        }
        Document doc = editor.openDocument();
        for (StructureProvider p : MimeLookup.getLookup(file.getMIMEType()).lookupAll(StructureProvider.class)) {
            List<StructureElement> elements = p.getStructure(doc);
            if (elements != null && !elements.isEmpty()) {
                return symbols(elements);
            }
        }
        return List.of();
    }

    private static List<Symbol> symbols(List<StructureElement> elements) {
        List<Symbol> out = new ArrayList<>();
        for (StructureElement e : elements) {
            Symbol s = new Symbol(SymbolKind.of(e.getKind()), cut(line(e.getName()), MAX_NAME),
                    e.getDetail() == null ? "" : cut(line(e.getDetail()), MAX_DETAIL), e.getSelectionStartOffset(),
                    e.getExpandedStartOffset(), e.getExpandedEndOffset());
            if (e.getChildren() != null) {
                s.children.addAll(symbols(e.getChildren()));
            }
            out.add(s);
        }
        return out;
    }
}
