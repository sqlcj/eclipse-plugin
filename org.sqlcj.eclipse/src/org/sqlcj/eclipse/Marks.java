package org.sqlcj.eclipse;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.ILog;
import org.eclipse.jface.text.source.Annotation;
import org.eclipse.jface.text.source.IAnnotationModel;
import org.eclipse.ui.IEditorInput;
import org.eclipse.ui.IURIEditorInput;
import org.eclipse.ui.texteditor.ITextEditor;
import org.osgi.framework.Bundle;
import org.osgi.framework.FrameworkUtil;

import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

/**
 * Deletes marks that LSP4E would leave behind. It marks a file of the workspace
 * with markers, and an open file from outside with annotations in its editor.
 */
final class Marks {

    private static final String TYPE = "org.sqlcj.eclipse.error";

    private Marks() {
    }

    static void deleteAll() {
        try {
            ResourcesPlugin.getWorkspace().getRoot().deleteMarkers(TYPE, true, IResource.DEPTH_INFINITE);
        } catch (CoreException e) {
            ILog.get().log(e.getStatus());
        }

        deleteInEditors(uri -> true);
    }

    /**
     * Deletes the marks in the editors of files that were opened from outside
     * the workspace and are a part of it now. LSP4E does not find them any more.
     */
    static void deleteOfImportedFiles() {
        deleteInEditors(
            uri -> Arrays.stream(ResourcesPlugin.getWorkspace().getRoot().findFilesForLocationURI(uri))
                .anyMatch(IFile::exists)
        );
    }

    /** Deletes the marks in editors of files that were opened from outside the workspace. */
    private static void deleteInEditors(Predicate<URI> selected) {
        Editors.forEach(editor -> {
            if (isFromOutside(editor) && selected.test(((IURIEditorInput) editor.getEditorInput()).getURI())) {
                deleteAnnotations(editor);
            }
        });
    }

    private static boolean isFromOutside(ITextEditor editor) {
        IEditorInput input = editor.getEditorInput();

        return input.getAdapter(IFile.class) == null
            && input instanceof IURIEditorInput file
            && SqlcjFiles.isSent(file.getURI());
    }

    private static void deleteAnnotations(ITextEditor editor) {
        IAnnotationModel model = editor.getDocumentProvider().getAnnotationModel(editor.getEditorInput());

        if (model == null) {
            return;
        }

        List<Annotation> annotations = new ArrayList<>();

        model.getAnnotationIterator().forEachRemaining(annotations::add);
        annotations.stream().filter(Marks::isOfLsp4e).forEach(model::removeAnnotation);
    }

    /** LSP4E keeps the class of its annotations to itself. */
    private static boolean isOfLsp4e(Annotation annotation) {
        Bundle bundle = FrameworkUtil.getBundle(annotation.getClass());

        return bundle != null && bundle.getSymbolicName().equals("org.eclipse.lsp4e");
    }
}
