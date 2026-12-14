package io.github.chris2011.netbeans.plugins.vscodelook.common;

import java.awt.Image;
import java.beans.BeanInfo;
import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileSystem;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.util.ImageUtilities;

/**
 * The icons NetBeans shows for files and folders (the node icon of their data object), wherever the side bar lists
 * files: changes, search results, the palette. Cached per extension; a file that does not exist (deleted in Git)
 * gets the icon of its kind through an empty stand-in in a memory file system.
 */
public final class FileIcons {

    private static final Map<String, Icon> BY_EXTENSION = new ConcurrentHashMap<>();
    private static final Icon NONE = new ImageIcon();
    private static Icon folder;
    private static Icon openFolder;
    private static FileSystem memory;

    private FileIcons() {
    }

    /** NetBeans' icon for this kind of file, or null. */
    public static Icon of(File f) {
        String name = f.getName();
        int dot = name.lastIndexOf('.');
        String ext = dot > 0 ? name.substring(dot + 1).toLowerCase(Locale.ROOT) : name;
        Icon icon = BY_EXTENSION.computeIfAbsent(ext, k -> load(f));
        return icon == NONE ? null : icon;
    }

    /** NetBeans' folder icon, open or closed. */
    public static synchronized Icon folder(boolean open) {
        if (folder == null) {
            try {
                FileObject dir = memory().getRoot().getFileObject("folder");
                if (dir == null) {
                    dir = memory().getRoot().createFolder("folder");
                }
                org.openide.nodes.Node node = DataObject.find(dir).getNodeDelegate();
                folder = ImageUtilities.image2Icon(node.getIcon(BeanInfo.ICON_COLOR_16x16));
                openFolder = ImageUtilities.image2Icon(node.getOpenedIcon(BeanInfo.ICON_COLOR_16x16));
            } catch (IOException | RuntimeException ex) {
                folder = javax.swing.UIManager.getIcon("Tree.closedIcon");
                openFolder = javax.swing.UIManager.getIcon("Tree.openIcon");
            }
        }
        return open ? openFolder : folder;
    }

    private static Icon load(File f) {
        try {
            FileObject fo = FileUtil.toFileObject(FileUtil.normalizeFile(f));
            if (fo == null || fo.isFolder()) {
                fo = standIn(f.getName());
            }
            Image img = DataObject.find(fo).getNodeDelegate().getIcon(BeanInfo.ICON_COLOR_16x16);
            return img == null ? NONE : ImageUtilities.image2Icon(img);
        } catch (IOException | RuntimeException ex) {
            return NONE;
        }
    }

    private static synchronized FileObject standIn(String name) throws IOException {
        FileObject files = FileUtil.createFolder(memory().getRoot(), "files"); // apart from the folder stand-in
        FileObject existing = files.getFileObject(name);
        return existing != null ? existing : files.createData(name);
    }

    private static synchronized FileSystem memory() {
        if (memory == null) {
            memory = FileUtil.createMemoryFileSystem();
        }
        return memory;
    }
}
