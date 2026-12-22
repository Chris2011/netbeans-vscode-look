package io.github.chris2011.netbeans.plugins.vscodelook.structure;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.awt.Image;
import java.awt.event.ActionEvent;
import java.beans.PropertyChangeEvent;
import java.io.CharConversionException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.prefs.PreferenceChangeListener;
import javax.swing.AbstractAction;
import javax.swing.Action;
import org.openide.filesystems.FileChangeAdapter;
import org.openide.filesystems.FileChangeListener;
import org.openide.filesystems.FileEvent;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataNode;
import org.openide.loaders.DataObject;
import org.openide.loaders.DataObjectNotFoundException;
import org.openide.nodes.AbstractNode;
import org.openide.nodes.Children;
import org.openide.nodes.FilterNode;
import org.openide.nodes.Node;
import org.openide.nodes.NodeListener;
import org.openide.nodes.NodeOp;
import org.openide.text.Line;
import org.openide.text.NbDocument;
import org.openide.util.RequestProcessor;
import org.openide.util.lookup.Lookups;
import org.openide.xml.XMLUtil;

/**
 * Files of the explorer that open like a folder and show their classes, methods, keys, ..., as Visual Studio's Solution
 * Explorer does. A file is read when it is opened in the tree, and again when it was saved. Double click: to the symbol.
 * Files that belong to another one are in it, too ({@link FileNesting}).
 */
public final class StructureNodes {

    /** Option: files show what is in them. */
    public static final String OPTION = "explorer.fileStructure";

    private static final RequestProcessor RP = new RequestProcessor(StructureNodes.class.getName(), 2);
    /** Key while the file is read. */
    private static final String WAIT = "\u0000wait";
    /** Start of the key of a file in this one. */
    private static final String NESTED = "\u0000file";

    /** The file nodes there are, told when the option changes. */
    private static final Set<FileNode> NODES = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    /** The children of folders there are, told when the rules change. */
    private static final Set<Files> FOLDERS = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private static final PreferenceChangeListener OPTION_CHANGED = e -> {
        if (OPTION.equals(e.getKey())) {
            List<FileNode> all;
            synchronized (NODES) {
                all = new ArrayList<>(NODES);
            }
            all.forEach(FileNode::update);
        } else if (FileNesting.OPTION.equals(e.getKey()) || FileNesting.RULES.equals(e.getKey())) {
            List<Files> all;
            synchronized (FOLDERS) {
                all = new ArrayList<>(FOLDERS);
            }
            org.openide.nodes.Children.MUTEX.postWriteRequest(() -> all.forEach(f -> f.nestAgain(() -> { })));
        }
    };

    static {
        Settings.prefs().addPreferenceChangeListener(OPTION_CHANGED);
    }

    private StructureNodes() {
    }

    static boolean isOn() {
        return Settings.prefs().getBoolean(OPTION, true);
    }

    /** What is in a file, as the children of a node; null: not known for this kind of file. */
    public static Node symbols(FileObject file) {
        if (!FileStructure.canRead(file)) {
            return null;
        }
        AbstractNode root = new AbstractNode(new SymbolChildren(new Model(file), ""));
        root.setDisplayName(file.getNameExt());
        return root;
    }

    /** The children of {@code original}, whose files can be opened, at every depth. */
    public static Children of(Node original) {
        return original.isLeaf() ? Children.LEAF : new Files(original);
    }

    /** The nodes of the files shown in the one of {@code n}. */
    public static List<Node> nested(Node n) {
        List<Node> out = new ArrayList<>();
        if (n instanceof FileNode && !((FileNode) n).nested.isEmpty()) {
            for (Node c : n.getChildren().getNodes()) {
                if (c instanceof FileNode) {
                    out.add(c);
                }
            }
        }
        return out;
    }

    /** The children of a folder: files that belong to another one are in that one. */
    public static class Files extends FilterNode.Children {
        /** Nodes shown in another one, with that one; null: to be found. */
        private java.util.Map<Node, Node> parents;

        public Files(Node original) {
            super(original);
            synchronized (FOLDERS) {
                FOLDERS.add(this);
            }
        }

        /** The copy of a folder. */
        protected Node folder(Node node) {
            return new FileNode(node, List.of(), this);
        }

        @Override
        protected final Node copyNode(Node node) {
            if (!node.isLeaf()) {
                return folder(node);
            }
            List<Node> in = new ArrayList<>();
            parents().forEach((child, parent) -> {
                if (parent.equals(node)) {
                    in.add(child);
                }
            });
            in.sort(java.util.Comparator.comparing(Node::getDisplayName, String.CASE_INSENSITIVE_ORDER));
            return new FileNode(node, in, this);
        }

        @Override
        protected Node[] createNodes(Node key) {
            return parents().containsKey(key) ? new Node[0] : super.createNodes(key);
        }

        private java.util.Map<Node, Node> parents() {
            if (parents == null) {
                parents = new HashMap<>();
                java.util.Map<FileObject, java.util.Map<String, Node>> folders = new HashMap<>(); // a project's view may mix files of several
                for (Node n : original.getChildren().snapshot()) {
                    // a lookup makes NetBeans open files of unknown types to see whether they are text
                    DataObject d = !n.isLeaf() ? null : n instanceof DataNode ? ((DataNode) n).getDataObject()
                            : n.getLookup().lookup(DataObject.class);
                    FileObject f = d == null ? null : d.getPrimaryFile();
                    if (f != null && f.isData() && f.getParent() != null) {
                        folders.computeIfAbsent(f.getParent(), k -> new HashMap<>()).put(f.getNameExt(), n);
                    }
                }
                for (java.util.Map<String, Node> files : folders.values()) {
                    FileNesting.parents(files.keySet()).forEach((child, parent) -> parents.put(files.get(child), files.get(parent)));
                }
            }
            return parents;
        }

        /** After {@code change} other files may belong together: only those nodes are made again. */
        void nestAgain(Runnable change) {
            java.util.Map<Node, Node> before = parents == null ? java.util.Map.of() : parents;
            parents = null;
            change.run();
            java.util.Map<Node, Node> now = parents();
            Set<Node> again = new java.util.HashSet<>();
            Set<Node> all = new java.util.HashSet<>(before.keySet());
            all.addAll(now.keySet());
            for (Node child : all) {
                Node old = before.get(child);
                Node in = now.get(child);
                if (!java.util.Objects.equals(old, in)) {
                    for (Node n : new Node[] {child, old, in}) {
                        for (Node up = n; up != null; up = now.get(up)) { // the one that is in the folder
                            again.add(up);
                        }
                    }
                }
            }
            again.forEach(this::refreshKey);
        }

        @Override
        protected void filterChildrenAdded(org.openide.nodes.NodeMemberEvent ev) {
            nestAgain(() -> super.filterChildrenAdded(ev));
        }

        @Override
        protected void filterChildrenRemoved(org.openide.nodes.NodeMemberEvent ev) {
            nestAgain(() -> super.filterChildrenRemoved(ev));
        }
    }

    /** A node of a project's view: with the node's own children, or the symbols of its file. */
    private static final class FileNode extends FilterNode {

        private final NodeListener leaf = new org.openide.nodes.NodeAdapter() { // FilterNode has others of these names
            @Override
            public void propertyChange(PropertyChangeEvent e) {
                // A folder stays one: NetBeans' source folders are a leaf for a moment while they look at their files, and a
                // tree that shows the children would get others in their place (empty rows). They follow the original anyway.
                if (Node.PROP_LEAF.equals(e.getPropertyName()) && !(getChildren() instanceof StructureNodes.Files)) {
                    update();
                }
            }
        };

        /** The files in this one, and the folder that makes their nodes. */
        final List<Node> nested;
        private final StructureNodes.Files folder;

        FileNode(Node original, List<Node> nested, StructureNodes.Files folder) {
            super(original, children(original, nested, folder));
            this.nested = nested;
            this.folder = folder;
            original.addNodeListener(NodeOp.weakNodeListener(leaf, original));
            synchronized (NODES) {
                NODES.add(this);
            }
        }

        private static org.openide.nodes.Children children(Node original, List<Node> nested, StructureNodes.Files folder) {
            if (!original.isLeaf()) {
                return new StructureNodes.Files(original);
            }
            DataObject d = isOn() ? original.getLookup().lookup(DataObject.class) : null;
            boolean read = d != null && FileStructure.canRead(d.getPrimaryFile());
            return read || !nested.isEmpty() ? new SymbolChildren(read ? new Model(d.getPrimaryFile()) : null, "", nested, folder)
                    : org.openide.nodes.Children.LEAF;
        }

        private void update() {
            org.openide.nodes.Children.MUTEX.postWriteRequest(() -> setChildren(children(getOriginal(), nested, folder)));
        }
    }

    /** The symbols of one file, by a key that stays the same when the file changes elsewhere. */
    private static final class Model {
        final FileObject file;
        private final Map<String, Symbol> symbols = new HashMap<>();
        /** Keys of the children of a key, "": of the file. */
        private final Map<String, List<String>> keys = new HashMap<>();
        /** Children the tree shows now. */
        private final Map<String, SymbolChildren> shown = new HashMap<>();
        private final RequestProcessor.Task read = RP.create(this::read);
        private final FileChangeListener saved = new FileChangeAdapter() {
            @Override
            public void fileChanged(FileEvent fe) {
                read.schedule(300);
            }
        };
        private FileChangeListener listening;

        Model(FileObject file) {
            this.file = file;
        }

        synchronized List<String> keys(String parent) {
            return keys.getOrDefault(parent, keys.isEmpty() ? List.of(WAIT) : List.of());
        }

        synchronized Symbol symbol(String key) {
            return symbols.get(key);
        }

        synchronized void show(String parent, SymbolChildren children) {
            shown.put(parent, children);
            if (listening == null) {
                listening = FileUtil.weakFileChangeListener(saved, file);
                file.addFileChangeListener(listening);
                read.schedule(0);
            }
        }

        synchronized void hide(String parent) {
            shown.remove(parent);
            if (parent.isEmpty() && listening != null) {
                file.removeFileChangeListener(listening);
                listening = null;
            }
        }

        private void read() {
            List<Symbol> now = FileStructure.read(file);
            Map<String, SymbolChildren> tell;
            synchronized (this) {
                symbols.clear();
                keys.clear();
                keys.put("", List.of());
                add("", now);
                tell = new HashMap<>(shown);
            }
            tell.forEach((parent, children) -> children.show(keys(parent)));
        }

        private void add(String parent, List<Symbol> list) {
            List<String> own = new ArrayList<>();
            for (Symbol s : list) {
                // a symbol that gets its first child is another node: a leaf cannot become a folder
                String base = parent + "\u0000" + s.kind + s.name + s.detail + (s.children.isEmpty() ? "" : "\u0001");
                String key = base;
                for (int n = 2; symbols.containsKey(key); n++) {
                    key = base + "\u0002" + n;
                }
                symbols.put(key, s);
                own.add(key);
                add(key, s.children);
            }
            if (!own.isEmpty()) {
                keys.put(parent, own);
            }
        }
    }

    private static final class SymbolChildren extends Children.Keys<String> {
        private final Model model;
        private final String parent;
        private final List<Node> nested;
        private final Files folder;

        SymbolChildren(Model model, String parent) {
            this(model, parent, List.of(), null);
        }

        /** {@code model} null: only the files that belong to this one. */
        SymbolChildren(Model model, String parent, List<Node> nested, Files folder) {
            this.model = model;
            this.parent = parent;
            this.nested = nested;
            this.folder = folder;
        }

        @Override
        protected void addNotify() {
            if (model != null) {
                model.show(parent, this);
            }
            show(model == null ? List.of() : model.keys(parent));
        }

        @Override
        protected void removeNotify() {
            if (model != null) {
                model.hide(parent);
            }
            setKeys(List.of());
        }

        void show(List<String> symbols) {
            List<String> keys = new ArrayList<>();
            for (int i = 0; i < nested.size(); i++) {
                keys.add(NESTED + i);
            }
            keys.addAll(symbols);
            setKeys(keys);
        }

        @Override
        protected Node[] createNodes(String key) {
            if (key.equals(WAIT)) {
                AbstractNode wait = new AbstractNode(Children.LEAF);
                wait.setDisplayName("Reading\u2026");
                return new Node[] {wait};
            }
            if (key.startsWith(NESTED)) {
                return new Node[] {folder.copyNode(nested.get(Integer.parseInt(key.substring(NESTED.length()))))};
            }
            Symbol s = model.symbol(key);
            return s == null ? new Node[0] : new Node[] {new SymbolNode(model, key, s)};
        }
    }

    private static final class SymbolNode extends AbstractNode {
        private final Model model;
        private final String key;
        private final Symbol symbol;
        private final Action open = new AbstractAction("Go to Source") {
            @Override
            public void actionPerformed(ActionEvent e) {
                open();
            }
        };

        SymbolNode(Model model, String key, Symbol symbol) {
            super(symbol.children.isEmpty() ? Children.LEAF : new SymbolChildren(model, key), Lookups.singleton(symbol));
            this.model = model;
            this.key = key;
            this.symbol = symbol;
            setName(symbol.name);
            setShortDescription(symbol.name + symbol.detail);
        }

        @Override
        public String getHtmlDisplayName() {
            try {
                return XMLUtil.toElementContent(symbol.name) + (symbol.detail.isEmpty() ? "" : "<font color=\""
                        + Colors.hex("nb.versioning.textannotation.color", "#8C8C8C", "#767676") + "\">"
                        + XMLUtil.toElementContent(symbol.detail) + "</font>");
            } catch (CharConversionException ex) {
                return null; // the plain name
            }
        }

        @Override
        public Image getIcon(int type) {
            return symbol.kind.image();
        }

        @Override
        public Image getOpenedIcon(int type) {
            return symbol.kind.image();
        }

        @Override
        public Action getPreferredAction() {
            return open;
        }

        @Override
        public Action[] getActions(boolean context) {
            return new Action[] {open};
        }

        private void open() {
            Symbol now = model.symbol(key); // where it is since the last change
            try {
                NbDocument.openDocument(DataObject.find(model.file), (now == null ? symbol : now).offset,
                        Line.ShowOpenType.OPEN, Line.ShowVisibilityType.FOCUS);
            } catch (DataObjectNotFoundException ex) {
                java.util.logging.Logger.getLogger(StructureNodes.class.getName()).log(java.util.logging.Level.INFO, null, ex);
            }
        }
    }

    /** E2E: what NetBeans' public API has for a file, also where there is a grammar. Not on the EDT. */
    public static String provided(FileObject file) throws java.io.IOException {
        return Symbol.print(FileStructure.provided(file), "");
    }
}
