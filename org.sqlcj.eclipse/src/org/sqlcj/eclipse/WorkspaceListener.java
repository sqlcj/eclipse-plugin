package org.sqlcj.eclipse;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IResourceChangeEvent;
import org.eclipse.core.resources.IResourceChangeListener;
import org.eclipse.core.resources.IResourceDelta;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.ILog;
import org.eclipse.lsp4j.FileChangeType;
import org.eclipse.lsp4j.FileEvent;

import java.util.ArrayList;
import java.util.List;

/** Does for changes in the workspace what LSP4E does not. */
final class WorkspaceListener implements IResourceChangeListener {

    @Override
    public void resourceChanged(IResourceChangeEvent event) {
        Changes changes = new Changes();

        try {
            event.getDelta().accept(changes::visit);
        } catch (CoreException e) {
            ILog.get().log(e.getStatus());
        }

        if (changes.fileAppeared) {
            Marks.deleteOfImportedFiles();
        }

        if (changes.configurationAppeared) {
            Server.connectEditors();
        }

        if (!changes.files.isEmpty()) {
            Server.filesChanged(changes.files);
        }
    }

    /** What of an event matters to sqlcj. */
    private static final class Changes {

        private final List<FileEvent> files = new ArrayList<>();
        private boolean fileAppeared;
        private boolean configurationAppeared;

        private boolean visit(IResourceDelta delta) {
            if (delta.getResource() instanceof IFile file && SqlcjFiles.isSqlOrConfiguration(file.getName())) {
                visit(file, delta);
            }

            return true;
        }

        private void visit(IFile file, IResourceDelta delta) {
            FileChangeType type = switch (delta.getKind()) {
                case IResourceDelta.ADDED -> FileChangeType.Created;
                case IResourceDelta.REMOVED -> FileChangeType.Deleted;
                default -> FileChangeType.Changed;
            };

            // A new mark is a change of the file too.
            if (type == FileChangeType.Changed
                && (delta.getFlags() & (IResourceDelta.CONTENT | IResourceDelta.REPLACED)) == 0) {
                return;
            }

            fileAppeared |= type == FileChangeType.Created;
            configurationAppeared |= type == FileChangeType.Created && SqlcjFiles.isConfiguration(file.getName());

            if (file.getLocationURI() != null) {
                files.add(new FileEvent(file.getLocationURI().toString(), type));
            }
        }
    }
}
