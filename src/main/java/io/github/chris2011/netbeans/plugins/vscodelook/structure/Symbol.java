package io.github.chris2011.netbeans.plugins.vscodelook.structure;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;

/** A class, function, key, ... of a file. Offsets are those of the editor's document (lines end with \n). */
final class Symbol {

    final SymbolKind kind;
    final String name;
    /** Parameters and type, "" without. */
    final String detail;
    /** Where its name is: the caret goes there. */
    final int offset;
    final int start;
    final int end;
    final List<Symbol> children = new ArrayList<>();

    Symbol(SymbolKind kind, String name, String detail, int offset, int start, int end) {
        this.kind = kind;
        this.name = name;
        this.detail = detail;
        this.offset = offset;
        this.start = start;
        this.end = end;
    }

    /** Symbols inside others become their children; functions directly in a type are its methods. */
    static List<Symbol> nest(List<Symbol> flat) {
        List<Symbol> sorted = new ArrayList<>(flat);
        sorted.sort(Comparator.comparingInt((Symbol s) -> s.start).thenComparingInt(s -> -s.end)
                .thenComparingInt(s -> s.offset));
        List<Symbol> top = new ArrayList<>();
        Deque<Symbol> open = new ArrayDeque<>();
        for (Symbol s : sorted) {
            while (!open.isEmpty() && (open.peek().end < s.end || open.peek().end <= s.start
                    || open.peek().start == s.start && open.peek().end == s.end)) { // "int x, y": both are the whole declaration
                open.pop();
            }
            Symbol in = open.peek();
            Symbol own = in != null && s.kind == SymbolKind.FUNCTION && (in.kind == SymbolKind.CLASS
                    || in.kind == SymbolKind.STRUCT || in.kind == SymbolKind.INTERFACE || in.kind == SymbolKind.ENUM)
                    ? new Symbol(SymbolKind.METHOD, s.name, s.detail, s.offset, s.start, s.end) : s;
            (in == null ? top : in.children).add(own);
            open.push(own);
        }
        return top;
    }

    /** As a tree of lines (tests, E2E). */
    static String print(List<Symbol> symbols, String indent) {
        StringBuilder sb = new StringBuilder();
        for (Symbol s : symbols) {
            sb.append(indent).append(s.kind.name().toLowerCase(java.util.Locale.ROOT)).append(' ').append(s.name).append(s.detail).append('\n')
                    .append(print(s.children, indent + "  "));
        }
        return sb.toString();
    }
}
