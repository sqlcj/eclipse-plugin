package org.sqlcj.eclipse;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.content.IContentType;
import org.eclipse.ui.IEditorDescriptor;
import org.eclipse.ui.IEditorInput;
import org.eclipse.ui.IFileEditorInput;
import org.eclipse.ui.IURIEditorInput;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.ide.IDE;
import org.eclipse.ui.ide.IEditorAssociationOverride;

/**
 * Opens sqlcj's files in the Generic Code Editor where an SQL editor of the
 * Data Tools would be the default. LSP4E cannot connect to those.
 */
public final class SqlEditorOverride implements IEditorAssociationOverride {

    @Override
    public IEditorDescriptor overrideDefaultEditor(
        IEditorInput input,
        IContentType contentType,
        IEditorDescriptor editor
    ) {
        if (editor == null
            || !editor.getId().startsWith("org.eclipse.datatools.")
            || !(input instanceof IURIEditorInput file)
            || !SqlcjFiles.isSent(file.getURI())
            || isChosenByUser(input)) {
            return editor;
        }

        IEditorDescriptor genericEditor = PlatformUI.getWorkbench()
            .getEditorRegistry()
            .findEditor("org.eclipse.ui.genericeditor.GenericEditor");

        return genericEditor == null ? editor : genericEditor;
    }

    /** Whether the user has opened this file with an editor of their choice. */
    private static boolean isChosenByUser(IEditorInput input) {
        if (!(input instanceof IFileEditorInput workspaceInput)) {
            return false;
        }

        IFile file = workspaceInput.getFile();

        try {
            return file.isAccessible() && file.getPersistentProperty(IDE.EDITOR_KEY) != null;
        } catch (CoreException e) {
            return false;
        }
    }

    @Override
    public IEditorDescriptor overrideDefaultEditor(
        String fileName,
        IContentType contentType,
        IEditorDescriptor editor
    ) {
        return editor;
    }

    @Override
    public IEditorDescriptor[] overrideEditors(
        IEditorInput input,
        IContentType contentType,
        IEditorDescriptor[] editors
    ) {
        return editors;
    }

    @Override
    public IEditorDescriptor[] overrideEditors(
        String fileName,
        IContentType contentType,
        IEditorDescriptor[] editors
    ) {
        return editors;
    }
}
