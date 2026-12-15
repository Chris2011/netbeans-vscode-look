package io.github.chris2011.netbeans.plugins.vscodelook.palette;

import java.util.List;
import java.util.function.BooleanSupplier;

/** One row of the command palette: what it shows and what it can do (SPEC.md 2b). */
public final class PaletteItem {

    /** One way to use an item; the first action of an item is what Enter runs. */
    public static final class Action {
        final String name;
        final Runnable run;

        public Action(String name, Runnable run) {
            this.name = name;
            this.run = run;
        }
    }

    /** A source of palette items (files, commands, options, ...). Searches run off the EDT. */
    public interface Provider {
        /** Section title. */
        String group();

        /** Prefix that selects only this provider ('>' commands, '#' symbols...), or 0 for none. */
        char prefix();

        /** Included in "Search Everywhere" without a prefix. */
        boolean everywhere();

        /** Best matches for the query (prefix already removed), at most {@code limit}; stop early when cancelled. */
        List<PaletteItem> search(String query, int limit, BooleanSupplier cancelled);
    }

    /** A setting with two or more states, shown as switch (two) or segments (more) on the right of the row. */
    public static final class Toggle {
        public final List<String> states;
        final java.util.function.IntSupplier current;
        final java.util.function.IntConsumer select;

        public Toggle(List<String> states, java.util.function.IntSupplier current, java.util.function.IntConsumer select) {
            this.states = states;
            this.current = current;
            this.select = select;
        }

        /** On/off from a boolean preference. */
        public static Toggle of(java.util.prefs.Preferences prefs, String key, boolean byDefault) {
            return new Toggle(List.of("Off", "On"), () -> prefs.getBoolean(key, byDefault) ? 1 : 0,
                    i -> prefs.putBoolean(key, i == 1));
        }

        void next() {
            select.accept((current.getAsInt() + 1) % states.size());
        }
    }

    /** Icon left of the label, may be null. */
    public volatile javax.swing.Icon icon;
    /** Not null for settings: Enter switches it, the palette stays open. */
    public Toggle toggle;

    public PaletteItem icon(javax.swing.Icon icon) {
        this.icon = icon;
        return this;
    }

    /** Makes this item a setting; its actions become "Switch" plus one "Set: state" per state. */
    public static PaletteItem toggle(String group, String label, String detail, Toggle toggle, javax.swing.Icon icon) {
        List<Action> actions = new java.util.ArrayList<>();
        actions.add(new Action("Switch", toggle::next));
        for (int i = 0; i < toggle.states.size(); i++) {
            int state = i;
            actions.add(new Action("Set: " + toggle.states.get(i), () -> toggle.select.accept(state)));
        }
        PaletteItem item = new PaletteItem(group, label, detail, "", 0, null, actions);
        item.toggle = toggle;
        item.icon = icon;
        return item;
    }

    final String group;
    public final String label;
    final String detail;
    final String hint;
    final int score;
    /** Matched character indexes in {@link #label}, may be null. */
    final int[] highlight;
    final List<Action> actions;
    /** The window a recently used item was used in (it is offered there only). */
    io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope scope =
            io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope.MAIN;

    public PaletteItem(String group, String label, String detail, String hint, int score, int[] highlight, List<Action> actions) {
        this.group = group;
        this.label = label;
        this.detail = detail == null ? "" : detail;
        this.hint = hint == null ? "" : hint;
        this.score = score;
        this.highlight = highlight;
        this.actions = actions;
    }

    /** Identity for the recently-used list. */
    /** Used in this window. */
    public boolean isOf(io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope scope) {
        return this.scope == scope;
    }

    String key() {
        return group + "\n" + label + "\n" + detail;
    }
}
