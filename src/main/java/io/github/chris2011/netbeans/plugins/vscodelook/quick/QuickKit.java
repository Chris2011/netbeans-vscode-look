package io.github.chris2011.netbeans.plugins.vscodelook.quick;

import io.github.chris2011.netbeans.plugins.vscodelook.structure.Grammars;
import java.awt.Component;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.Action;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.KeyStroke;
import javax.swing.text.Document;
import javax.swing.text.JTextComponent;
import javax.swing.text.TextAction;
import org.netbeans.editor.Utilities;
import org.netbeans.editor.ext.ExtKit;
import org.netbeans.modules.editor.NbEditorKit;
import org.openide.awt.Mnemonics;

/** NetBeans' editor for one file, in any language: what it needs to know of the text comes from tree-sitter ({@link QuickCode}). */
final class QuickKit extends NbEditorKit {

    private final String fileName;

    QuickKit(String fileName) {
        this.fileName = fileName;
    }

    @Override
    public String getContentType() {
        return QuickPlatform.mimeType(fileName);
    }

    @Override
    public Document createDefaultDocument() {
        Document doc = super.createDefaultDocument();
        doc.putProperty(QuickCode.class, new QuickCode(doc, fileName, getContentType()));
        return doc;
    }

    @Override
    protected Action[] createActions() {
        List<Action> own = new ArrayList<>();
        own.add(new Menu());
        String comment = lineComment();
        if (comment != null) {
            own.add(new ExtKit.CommentAction(comment));
            own.add(new ExtKit.UncommentAction(comment));
            own.add(new ExtKit.ToggleCommentAction(comment));
        }
        return TextAction.augmentList(super.createActions(), own.toArray(new Action[0]));
    }

    /** The context menu: that of the IDE is made of actions of its windows and projects. */
    private static final class Menu extends ExtKit.BuildPopupMenuAction {

        private static final String[] ACTIONS = {undoAction, redoAction, null, cutAction, copyAction, pasteAction, selectAllAction, null,
            ExtKit.findAction, ExtKit.replaceAction, ExtKit.gotoAction, null, ExtKit.toggleCommentAction, null,
            collapseAllFoldsAction, expandAllFoldsAction};

        @Override
        protected JPopupMenu buildPopupMenu(JTextComponent target) {
            JPopupMenu menu = createPopupMenu(target);
            for (String name : ACTIONS) {
                addAction(target, menu, name);
                Component last = menu.getComponentCount() == 0 ? null : menu.getComponent(menu.getComponentCount() - 1);
                if (name != null && last instanceof JMenuItem) {
                    Mnemonics.setLocalizedText((JMenuItem) last, name.equals(ExtKit.gotoAction) ? "&Go to Line..." : ((JMenuItem) last).getText());
                    KeyStroke[] keys = target.getKeymap().getKeyStrokesForAction(Utilities.getKit(target).getActionByName(name));
                    for (int i = keys == null ? -1 : keys.length - 1; i >= 0; i--) { // rather Ctrl+F than the key "Find"
                        if (Character.isLetter(keys[i].getKeyCode()) && keys[i].getKeyCode() <= KeyEvent.VK_Z) {
                            ((JMenuItem) last).setAccelerator(keys[i]);
                        }
                    }
                }
            }
            return menu;
        }
    }

    /** What makes a line a comment; null: nothing known. */
    private String lineComment() {
        String grammar = Grammars.of(fileName);
        String type = grammar != null ? grammar : fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        switch (type) {
            case "html": case "css": case "xml": case "markdown": case "json": case "vue": case "svelte":
            case "txt": case "log": case "csv":
                return null;
            case "python": case "ruby": case "bash": case "yaml": case "toml": case "hcl": case "make": case "properties":
            case "conf": case "ps1": case "env": case "gitignore": case "gitattributes": case "editorconfig": case "dockerfile":
                return "#";
            case "lua": case "sql":
                return "--";
            case "ini": case "cfg":
                return ";";
            case "bat": case "cmd":
                return "REM ";
            default:
                return grammar != null || type.equals("gradle") || type.equals("groovy") ? "//" : null;
        }
    }
}
