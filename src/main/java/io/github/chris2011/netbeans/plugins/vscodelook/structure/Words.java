package io.github.chris2011.netbeans.plugins.vscodelook.structure;

import io.github.treesitter.ktreesitter.Language;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What can be completed in a file by itself: its symbols, the words of its language and all other words in it. */
public final class Words {

    /** {@code kind}: "method", "class", ..., "keyword", or "" for any word; {@code detail}: parameters and type. */
    public record Word(String text, String detail, String kind) {
    }

    private static final Pattern WORD = Pattern.compile("[\\p{L}_$][\\p{L}\\p{N}_$]+");
    /** In these a name may have a dash. */
    private static final Pattern DASHED = Pattern.compile("[\\p{L}_$][\\p{L}\\p{N}_$-]*[\\p{L}\\p{N}_$]");

    private Words() {
    }

    /** {@code except}: where the word begins that is being typed. Not on the EDT. */
    public static Collection<Word> of(String text, String fileName, int except) {
        Map<String, Word> out = new LinkedHashMap<>();
        String grammar = Grammars.of(fileName);
        Grammars.Grammar g = grammar == null ? null : Grammars.load(grammar);
        if (g != null) {
            symbols(FileStructure.parse(text, grammar), except, out);
            for (String k : keywords(g.language)) {
                out.putIfAbsent(k, new Word(k, "", "keyword"));
            }
        }
        for (Matcher m = pattern(fileName).matcher(text); m.find();) {
            if (m.start() != except) {
                out.putIfAbsent(m.group(), new Word(m.group(), "", ""));
            }
        }
        return out.values();
    }

    /** Where the word before {@code offset} begins. */
    public static int start(CharSequence text, int offset, String fileName) {
        boolean dash = pattern(fileName) == DASHED;
        int i = offset;
        while (i > 0 && (Character.isJavaIdentifierPart(text.charAt(i - 1)) || dash && text.charAt(i - 1) == '-')) {
            i--;
        }
        return i;
    }

    private static Pattern pattern(String fileName) {
        return fileName.toLowerCase(Locale.ROOT).matches(".*\\.(css|scss|less|html?|xhtml|vue|svelte|xml|svg|ya?ml|toml)") ? DASHED : WORD;
    }

    private static void symbols(List<Symbol> symbols, int except, Map<String, Word> out) {
        for (Symbol s : symbols) {
            if (s.offset != except && WORD.matcher(s.name).matches()) {
                out.putIfAbsent(s.name, new Word(s.name, s.detail, s.kind.name().toLowerCase(Locale.ROOT)));
            }
            symbols(s.children, except, out);
        }
    }

    /** The grammar has each word of its language as a part without a name of its own. */
    private static List<String> keywords(Language language) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < language.getSymbolCount(); i++) {
            String name = language.symbolName((short) i);
            if (name != null && !language.isNamed((short) i) && name.matches("@?[A-Za-z][A-Za-z_]+") && !name.startsWith("aux_")) {
                out.add(name);
            }
        }
        return out;
    }
}
