package org.sqlcj.eclipse;

import org.eclipse.core.filebuffers.FileBuffers;
import org.eclipse.core.filebuffers.IFileBuffer;
import org.eclipse.core.filebuffers.ITextFileBuffer;
import org.eclipse.core.filebuffers.ITextFileBufferManager;
import org.eclipse.core.filebuffers.LocationKind;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.ILog;
import org.eclipse.core.runtime.IPath;
import org.eclipse.lsp4e.LSPEclipseUtils;
import org.eclipse.ui.IPartListener2;
import org.eclipse.ui.IWindowListener;
import org.eclipse.ui.IWorkbenchPartReference;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.texteditor.ITextEditor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Keeps the unsaved text of open files. Eclipse has one counted buffer for a
 * file. LSP4E remembers a file whose buffer it has already given back, and gives
 * it back again when it disconnects the file from the server. That would take
 * the text from the open editor. So the plugin counts as one more user of the
 * buffer, from the opening of the first editor to the closing of the last one.
 *
 * <p>Everything here runs in the UI thread.
 */
final class OpenFiles implements IPartListener2, IWindowListener {

    /** The buffers the plugin uses, by the path of their file in the workspace. */
    private static final Map<IPath, IFileBuffer> HELD = new HashMap<>();

    private OpenFiles() {
    }

    /** Watches the editors of all windows from now on. */
    static void watch() {
        if (!PlatformUI.isWorkbenchRunning()) {
            return;
        }

        PlatformUI.getWorkbench().getDisplay().asyncExec(() -> {
            OpenFiles listener = new OpenFiles();

            for (IWorkbenchWindow window : PlatformUI.getWorkbench().getWorkbenchWindows()) {
                window.getPartService().addPartListener(listener);
            }

            PlatformUI.getWorkbench().addWindowListener(listener);
            update();
        });
    }

    /** Holds the buffers that open editors use, and gives back the others. */
    static void update() {
        Editors.visit(editors -> {
            Map<IPath, ITextFileBuffer> used = new HashMap<>();
            Map<IPath, ITextFileBuffer> sent = new HashMap<>();

            for (ITextEditor editor : editors) {
                IFile file = editor.getEditorInput().getAdapter(IFile.class);
                ITextFileBuffer buffer = file == null ? null : buffer(file.getFullPath());

                if (buffer != null && buffer.getDocument() == Editors.document(editor)) {
                    used.put(file.getFullPath(), buffer);

                    if (SqlcjFiles.isSent(file.getLocationURI())) {
                        sent.put(file.getFullPath(), buffer);
                    }
                }
            }

            for (Map.Entry<IPath, IFileBuffer> held : List.copyOf(HELD.entrySet())) {
                if (used.get(held.getKey()) != held.getValue()) {
                    HELD.remove(held.getKey());
                    release(held.getKey(), held.getValue());
                }
            }

            sent.forEach((path, buffer) -> {
                if (!HELD.containsKey(path)) {
                    hold(path);
                    HELD.put(path, buffer);
                }
            });
        });
    }

    private static void hold(IPath path) {
        connect(path);
        // LSP4E forgets the file, and gives its buffer back now if it still has it or
        // only remembers it. It cannot remember the file again while the buffer lives.
        LSPEclipseUtils.disconnectFromFileBuffer(path);

        // The editor alone is left, so LSP4E has taken what was just connected.
        if (!buffer(path).isShared()) {
            connect(path);
        }
    }

    private static void connect(IPath path) {
        try {
            manager().connect(path, LocationKind.IFILE, null);
        } catch (CoreException e) {
            ILog.get().log(e.getStatus());
        }
    }

    private static void release(IPath path, IFileBuffer buffer) {
        // Another buffer is one that somebody has opened since.
        if (buffer(path) != buffer) {
            return;
        }

        try {
            manager().disconnect(path, LocationKind.IFILE, null);
        } catch (CoreException e) {
            ILog.get().log(e.getStatus());
        }
    }

    private static ITextFileBuffer buffer(IPath path) {
        return manager().getTextFileBuffer(path, LocationKind.IFILE);
    }

    private static ITextFileBufferManager manager() {
        return FileBuffers.getTextFileBufferManager();
    }

    @Override
    public void partOpened(IWorkbenchPartReference part) {
        update();
    }

    @Override
    public void partClosed(IWorkbenchPartReference part) {
        update();
    }

    /** The editor has another file, or its file has another name. */
    @Override
    public void partInputChanged(IWorkbenchPartReference part) {
        update();
    }

    @Override
    public void windowOpened(IWorkbenchWindow window) {
        window.getPartService().addPartListener(this);
        update();
    }

    @Override
    public void windowClosed(IWorkbenchWindow window) {
        update();
    }

    @Override
    public void windowActivated(IWorkbenchWindow window) {
        // Only opening and closing matter.
    }

    @Override
    public void windowDeactivated(IWorkbenchWindow window) {
        // Only opening and closing matter.
    }
}
