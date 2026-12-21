package io.github.chris2011.netbeans.plugins.vscodelook.language;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.JEditorPane;
import javax.swing.event.ChangeListener;
import javax.swing.text.Document;
import javax.swing.text.EditorKit;
import javax.swing.text.JTextComponent;
import javax.swing.text.StyledDocument;
import org.netbeans.api.editor.mimelookup.MimePath;
import org.netbeans.api.lexer.Language;
import org.netbeans.modules.parsing.api.Source;
import org.netbeans.spi.lexer.MutableTextInput;
import org.netbeans.spi.lexer.TokenHierarchyControl;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileStateInvalidException;
import org.openide.filesystems.FileUtil;
import org.openide.text.CloneableEditorSupport;
import org.openide.text.NbDocument;
import org.openide.util.ChangeSupport;

/**
 * The language mode of one open document, like VS Code's (SPEC.md 2z): the file stays open, its document gets another
 * MIME type and its editor the kit of that type. The lexer (syntax colors), highlighting, folds, code completion and the
 * parser follow at once; other files of the type, and this file when opened again, keep their own.
 */
public final class LanguageMode {

    /** NetBeans' document property of the MIME type ({@code BaseDocument.MIME_TYPE_PROP}). */
    static final String MIME = "mimeType";
    /** The document's own MIME type, kept while it has another one. */
    static final String OWN = "vscodelook.ownMimeType";
    private static final Logger LOG = Logger.getLogger(LanguageMode.class.getName());
    private static final ChangeSupport CHANGES = new ChangeSupport(LanguageMode.class);
    private static List<Lang> languages;
    /** Types written in capitals, as VS Code names them. */
    private static final java.util.Set<String> ACRONYMS = java.util.Set.of("html", "xhtml", "css", "scss", "sass", "xml",
            "json", "yaml", "yml", "sql", "php", "jsp", "js", "ts", "jsx", "tsx", "csv", "toml", "ini", "svg", "dtd", "xsd",
            "hcl", "gsp", "http");

    /** A language to choose: MIME type and name. */
    public record Lang(String mime, String name) {
    }

    private LanguageMode() {
    }

    public static String mime(Document doc) {
        Object m = doc.getProperty(MIME);
        return m == null ? "text/plain" : m.toString();
    }

    /** The type of the file: what the document had before a switch. */
    public static String own(Document doc) {
        Object o = doc.getProperty(OWN);
        return o != null ? o.toString() : mime(doc);
    }

    /**
     * Switches the editor to {@code mime}: its document ({@link #set(Document, String)}), then the kit of the type. With
     * the kit the editor gets an empty document of the type; given its own one back, NetBeans makes highlighting, folds
     * and completion for the new type. Caret and scroll position stay.
     */
    public static void set(JTextComponent pane, String mime) {
        Document doc = pane.getDocument();
        if (mime.equals(mime(doc))) {
            return;
        }
        int dot = pane.getCaret().getDot();
        int mark = pane.getCaret().getMark();
        Rectangle seen = pane.getVisibleRect();
        // the editor has an empty document for a moment: a caret past its end fails in NetBeans' caret highlighting;
        // moved while the old type still lexes
        pane.getCaret().setDot(0);
        set(doc, mime);
        try {
            if (pane instanceof JEditorPane) {
                // the kit of the type, else NetBeans' plain one (a type without its own kit, as C++ without its module)
                ((JEditorPane) pane).setEditorKit((EditorKit) CloneableEditorSupport.getEditorKit(mime).clone());
            }
        } finally {
            if (pane.getDocument() != doc) {
                try {
                    pane.setDocument(doc);
                } catch (RuntimeException e) {
                    // a lexer of the type failing in a listener (NetBeans' Markdown grammar has a pattern its regex
                    // library rejects); the editor has its document then already
                    LOG.log(Level.FINE, "document after the switch", e);
                }
            }
        }
        try {
            int len = doc.getLength();
            pane.getCaret().setDot(Math.min(mark, len));
            pane.getCaret().moveDot(Math.min(dot, len));
            pane.scrollRectToVisible(seen);
        } catch (RuntimeException e) {
            LOG.log(Level.FINE, "caret after the switch", e); // the same, while the caret moves
        }
    }

    /**
     * Gives the document the type {@code mime}; its own type resets it. Lexes it again at once; the next completion and
     * parse go by the new type.
     */
    public static void set(Document doc, String mime) {
        if (mime.equals(mime(doc))) {
            return;
        }
        String own = own(doc);
        doc.putProperty(OWN, mime.equals(own) ? null : own);
        doc.putProperty(MIME, mime); // NetBeans' document takes on the settings of the type (BaseDocument.setMimeType)
        doc.putProperty(Language.class, Language.find(mime));
        doc.putProperty(Source.class, null); // the parsing API makes a source of the new type for it
        relex(doc);
        CHANGES.fireChange();
    }

    /**
     * The lexer of a document keeps its language, also when switched off and on: the old one stops (edits no longer lex
     * it) and goes from the document, so the next one asked for ({@code TokenHierarchy.get}) is of the new type.
     */
    private static void relex(Document doc) {
        Object input = doc.getProperty(MutableTextInput.class);
        if (!(input instanceof MutableTextInput)) {
            return; // not lexed yet: starts with the new type
        }
        TokenHierarchyControl<?> control = ((MutableTextInput<?>) input).tokenHierarchyControl();
        Runnable off = () -> control.setActive(false);
        if (doc instanceof StyledDocument) {
            NbDocument.runAtomic((StyledDocument) doc, off);
        } else {
            off.run();
        }
        doc.putProperty(MutableTextInput.class, null);
    }

    public static void addChangeListener(ChangeListener l) {
        CHANGES.addChangeListener(l);
    }

    public static void removeChangeListener(ChangeListener l) {
        CHANGES.removeChangeListener(l);
    }

    /** NetBeans' name of the type (as in Options › Fonts &amp; Colors), else one made from it. */
    public static String name(String mime) {
        if ("text/plain".equals(mime)) {
            return "Plain Text";
        }
        FileObject f = MimePath.validate(mime) ? FileUtil.getConfigFile("Editors/" + mime) : null;
        if (f != null) {
            try {
                String n = f.getFileSystem().getDecorator().annotateName(f.getNameExt(), Collections.singleton(f));
                if (n != null && !n.isBlank() && !n.equals(f.getNameExt())) {
                    return n;
                }
            } catch (FileStateInvalidException e) {
                // the name from the type then
            }
        }
        return pretty(mime);
    }

    /** The name with the type, as the status bar shows it: "Java (text/x-java)". */
    public static String label(String mime) {
        return name(mime) + " (" + mime + ")";
    }

    /** "text/x-java" → "Java", "text/x-ext-md" (a type by file extension) → "MD". */
    static String pretty(String mime) {
        String sub = mime.substring(mime.indexOf('/') + 1);
        if (sub.startsWith("x-ext-") && sub.length() > 6) {
            return sub.substring(6).toUpperCase(Locale.ROOT);
        }
        if (sub.startsWith("x-")) {
            sub = sub.substring(2);
        }
        if (ACRONYMS.contains(sub)) {
            return sub.toUpperCase(Locale.ROOT);
        }
        return sub.isEmpty() ? mime : sub.substring(0, 1).toUpperCase(Locale.ROOT) + sub.substring(1);
    }

    /**
     * The types NetBeans has editor settings for (folders below Editors), by name; Plain Text too. Read from the
     * folders only: asking each for its lexer would load all of them (over a thousand with TextMate grammars).
     */
    public static synchronized List<Lang> languages() {
        if (languages == null) {
            Map<String, Lang> found = new TreeMap<>();
            FileObject editors = FileUtil.getConfigFile("Editors");
            for (FileObject type : editors == null ? new FileObject[0] : editors.getChildren()) {
                for (FileObject sub : type.isFolder() ? type.getChildren() : new FileObject[0]) {
                    String mime = type.getNameExt() + "/" + sub.getNameExt();
                    if (sub.isFolder() && MimePath.validate(mime)) {
                        found.put(mime, new Lang(mime, name(mime)));
                    }
                }
            }
            found.put("text/plain", new Lang("text/plain", "Plain Text"));
            List<Lang> sorted = new ArrayList<>(found.values());
            sorted.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
            languages = List.copyOf(sorted);
        }
        return languages;
    }

    /**
     * Languages whose name or type contains {@code filter} (any case): the name as typed first, then names starting
     * with it, then names with it inside, then types with it.
     */
    static List<Lang> filter(List<Lang> all, String filter) {
        String f = filter.trim().toLowerCase(Locale.ROOT);
        List<List<Lang>> ranks = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        for (Lang l : all) {
            String name = l.name().toLowerCase(Locale.ROOT);
            int rank = f.isEmpty() || name.equals(f) ? 0 : name.startsWith(f) ? 1 : name.contains(f) ? 2
                    : l.mime().contains(f) ? 3 : -1;
            if (rank >= 0) {
                ranks.get(rank).add(l);
            }
        }
        List<Lang> out = new ArrayList<>();
        ranks.forEach(out::addAll);
        return out;
    }
}
