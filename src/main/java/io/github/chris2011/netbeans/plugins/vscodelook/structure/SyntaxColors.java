package io.github.chris2011.netbeans.plugins.vscodelook.structure;

import io.github.treesitter.ktreesitter.InputEncoding;
import io.github.treesitter.ktreesitter.Node;
import io.github.treesitter.ktreesitter.Parser;
import io.github.treesitter.ktreesitter.QueryCapture;
import io.github.treesitter.ktreesitter.QueryMatch;
import io.github.treesitter.ktreesitter.Tree;
import io.github.treesitter.ktreesitter.TreeCursor;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.Iterator;

/**
 * The kind of every character of a text, for its color. One set of rules for all languages: the grammars name the parts
 * of their trees much alike ("line_comment", "string_literal", "type_identifier"), and a word of the language itself is a
 * node without a name. Needs no NetBeans: the Quick Editor runs without it.
 */
public final class SyntaxColors {

    public static final byte TEXT = 0;
    public static final byte COMMENT = 1;
    public static final byte STRING = 2;
    public static final byte NUMBER = 3;
    public static final byte KEYWORD = 4;
    public static final byte TYPE = 5;
    public static final byte FUNCTION = 6;
    public static final byte FIELD = 7;
    public static final int KINDS = 8;

    /** Values of {@link Grammars.Grammar#colors} besides the kinds + 1: nothing of its own, a name whose place decides. */
    private static final byte NONE = 20;
    private static final byte NAME = 21;

    private SyntaxColors() {
    }

    /** Null: no grammar for this file name. Not on the EDT. */
    public static byte[] of(String text, String fileName) {
        String grammar = Grammars.of(fileName);
        if (grammar == null || Grammars.load(grammar) == null) {
            return null;
        }
        byte[] out = new byte[text.length()];
        paint(text, grammar, 0, out);
        return out;
    }

    /** {@code shift}: where {@code text} starts in the file (a script in HTML). */
    private static void paint(String text, String grammar, int shift, byte[] out) {
        Grammars.Grammar g = Grammars.load(grammar);
        if (g == null) {
            return;
        }
        Tree tree = new Parser(g.language).parse(text, InputEncoding.UTF_16LE, null);
        walk(g, tree, shift, out);
        if (g.injects) {
            for (Iterator<QueryMatch> it = g.query.exec(tree.getRootNode()).matches().iterator(); it.hasNext();) {
                for (QueryCapture c : it.next().getCaptures()) {
                    if (c.name().startsWith("inject.")) {
                        int from = Math.min(text.length(), c.node().getStartByte() / 2);
                        int to = Math.min(text.length(), c.node().getEndByte() / 2);
                        Arrays.fill(out, shift + from, shift + to, TEXT);
                        paint(text.substring(from, to), c.name().substring(7), shift + from, out);
                    }
                }
            }
        }
    }

    /** Parents first, so what lies in a part overrides it. Without recursion: a long sum is a tree thousands deep. */
    private static void walk(Grammars.Grammar g, Tree tree, int shift, byte[] out) {
        TreeCursor cursor = tree.walk();
        Deque<String> parents = new ArrayDeque<>();
        parents.push("");
        while (true) {
            Node n = cursor.getCurrentNode();
            int symbol = n.getSymbol() & 0xFFFF;
            byte kind = g.colors[symbol];
            if (kind == 0) {
                kind = g.colors[symbol] = kind(n.getType(), n.isNamed());
            }
            if (kind == NAME) {
                kind = byPlace(parents, cursor.getCurrentFieldName(), n.getType());
            }
            if (kind != NONE) {
                Arrays.fill(out, Math.min(out.length, shift + n.getStartByte() / 2),
                        Math.min(out.length, shift + n.getEndByte() / 2), (byte) (kind - 1));
            }
            String field = kind == COMMENT + 1 ? null : cursor.getCurrentFieldName();
            if (kind != COMMENT + 1 && cursor.gotoFirstChild()) {
                String type = n.getType();
                // the last name in a.b() is what is called
                boolean called = type.matches(".*(member|field|selector|attribute|scoped|navigation|qualified).*")
                        && parents.peek().matches(".*(call|invocation).*");
                parents.push((called ? "call of " : "key".equals(field) ? "key of " : "") + type);
                continue;
            }
            while (!cursor.gotoNextSibling()) {
                if (!cursor.gotoParent()) {
                    return;
                }
                parents.pop();
            }
        }
    }

    /** The kind + 1 of a part by its name alone. */
    private static byte kind(String type, boolean named) {
        if (!named) {
            return (byte) (type.matches("[@#]?[A-Za-z][A-Za-z_]*!?") ? KEYWORD + 1 : NONE);
        }
        if (type.contains("comment") || type.equals("Comment")) {
            return COMMENT + 1;
        }
        if (type.matches("string_(content|fragment)")) { // as the string around it, which may be a key
            return NONE;
        }
        if (type.matches(".*(substitution|interpolation|expansion).*")) {
            return TEXT + 1;
        }
        if (type.matches("identifier|name|word|variable_name|simple_identifier|constant|bare_key|quoted_key|dotted_key|"
                + "Name|string|flow_node|(property|field|shorthand_property|namespace|package|private_property)_identifier.*"
                + "|(plain|double_quote|single_quote|string)_scalar")) {
            return NAME;
        }
        if (type.matches(".*(string|char_literal|character|template_literal|heredoc|regex|quoted|attribute_value|AttValue"
                + "|code_span|fenced_code_block|link_destination|block_scalar|system_lib).*")) {
            return STRING + 1;
        }
        if (type.matches("(primitive|predefined|void|boolean|integral|floating_point|builtin)_type|this|self|super|true|false"
                + "|null|nil|none|None|boolean|undefined|(null|boolean|nil|bool)(_literal|_scalar|_lit)?|tag_name|atx_heading"
                + "|setext_heading|modifier|property_modifier|visibility_modifier|important")) {
            return KEYWORD + 1;
        }
        if (type.matches(".*(integer|float|number|decimal|hex_|octal|binary_int|numeric|int_lit|real_lit|color_value|unit).*")) {
            return NUMBER + 1;
        }
        if (type.matches("type_identifier|class_name|id_name|annotation|marker_annotation|decorator|attribute_item")) {
            return TYPE + 1;
        }
        if (type.matches("attribute_name|property_name|feature_name")) {
            return FIELD + 1;
        }
        return NONE;
    }

    /** The kind + 1 of a name or string by what it is a part of. */
    private static byte byPlace(Deque<String> parents, String field, String type) {
        String parent = parents.peek();
        String f = field == null ? "" : field;
        if (f.equals("key") || type.endsWith("_key") || parent.equals("Attribute")) {
            return FIELD + 1;
        }
        if (type.contains("scalar") || type.equals("string") || type.equals("flow_node")) { // a key of YAML lies deeper
            Iterator<String> up = parents.iterator();
            if (up.next().startsWith("key of ") || up.hasNext() && up.next().startsWith("key of ")) {
                return FIELD + 1;
            }
            return (byte) (type.equals("flow_node") ? NONE : STRING + 1);
        }
        if (parent.matches("STag|ETag|EmptyElemTag")) {
            return KEYWORD + 1;
        }
        if (f.matches("name|declarator") && parent.matches(".*(function|method|constructor|_fn_).*")
                || f.equals("function") || f.equals("name") && parent.matches(".*(call|invocation).*")
                || f.matches("property|field|attribute|name|suffix") && parent.startsWith("call of ")
                || parent.equals("command_name")) {
            return FUNCTION + 1;
        }
        if (f.equals("name") && parent.matches(".*(class|interface|enum|struct|record|trait|union|namespace)_.*")) {
            return TYPE + 1;
        }
        if (type.matches(".*(property|field).*_identifier.*") || type.equals("variable_name")) {
            return FIELD + 1;
        }
        return NONE;
    }
}
