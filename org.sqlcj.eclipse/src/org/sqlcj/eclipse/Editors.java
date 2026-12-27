package org.sqlcj.eclipse;

import org.eclipse.jface.text.IDocument;
import org.eclipse.ui.IWorkbenchPage;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.texteditor.IDocumentProvider;
import org.eclipse.ui.texteditor.ITextEditor;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** The open text editors. */
final class Editors {

    private Editors() {
    }

    /** Runs an action later, in the UI thread, for each text editor that Eclipse has created. */
    static void forEach(Consumer<ITextEditor> action) {
        visit(editors -> editors.forEach(action));
    }

    /** Runs an action later, in the UI thread, with the text editors that Eclipse has created. */
    static void visit(Consumer<List<ITextEditor>> action) {
        // The workspace still changes while Eclipse closes.
        if (!PlatformUI.isWorkbenchRunning()) {
            return;
        }

        PlatformUI.getWorkbench()
            .getDisplay()
            .asyncExec(
                () -> action.accept(
                    Arrays.stream(PlatformUI.getWorkbench().getWorkbenchWindows())
                        .map(IWorkbenchWindow::getPages)
                        .flatMap(Arrays::stream)
                        .map(IWorkbenchPage::getEditorReferences)
                        .flatMap(Arrays::stream)
                        .map(reference -> reference.getEditor(false))
                        .filter(Objects::nonNull)
                        .map(editor -> editor.getAdapter(ITextEditor.class))
                        .filter(Objects::nonNull)
                        .toList()
                )
            );
    }

    /** The document of an editor, or null when it has none. */
    static IDocument document(ITextEditor editor) {
        IDocumentProvider provider = editor.getDocumentProvider();

        return provider == null ? null : provider.getDocument(editor.getEditorInput());
    }
}
