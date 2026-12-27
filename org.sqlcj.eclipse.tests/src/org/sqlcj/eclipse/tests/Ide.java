package org.sqlcj.eclipse.tests;

import org.eclipse.core.filebuffers.FileBuffers;
import org.eclipse.core.filebuffers.LocationKind;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IProjectDescription;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.IWorkspace;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.commands.common.CommandException;
import org.eclipse.core.runtime.IPath;
import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.jface.dialogs.Dialog;
import org.eclipse.jface.text.BadLocationException;
import org.eclipse.jface.text.IDocument;
import org.eclipse.jface.text.ITextSelection;
import org.eclipse.jface.text.ITextViewer;
import org.eclipse.jface.text.Position;
import org.eclipse.jface.text.codemining.ICodeMining;
import org.eclipse.jface.text.source.Annotation;
import org.eclipse.jface.text.source.IAnnotationModel;
import org.eclipse.jface.text.source.ISourceViewer;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;
import org.eclipse.ui.IWorkbenchPage;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.handlers.IHandlerService;
import org.eclipse.ui.ide.IDE;
import org.eclipse.ui.part.FileEditorInput;
import org.eclipse.ui.texteditor.ITextEditor;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a user sees and does in the workbench. */
final class Ide {

    private static final String LINK = "Go to SQL Query";
    private static final int TIME_LIMIT_SECONDS = 45;

    private static final AtomicInteger PROJECTS = new AtomicInteger();

    /** A marked text and its line, counted from 0. */
    record Mark(int line, String text) {
    }

    private Ide() {
    }

    /**
     * Imports a directory as a project, which stays where it is. Its name is a
     * new one, because Eclipse keeps some things of a deleted project.
     *
     * <p>Eclipse itself, also without the plugin, loses the location of less than
     * one in a hundred projects that are imported this fast, and then takes an empty
     * directory of the workspace. Such a project is imported again.
     */
    static IProject importProject(Path directory) throws Exception {
        IProject project = importOnce(directory);

        for (int i = 0; i < 5 && !IPath.fromPath(directory).equals(project.getLocation()); i++) {
            project.delete(false, true, null);
            project = importOnce(directory);
        }

        assertEquals(IPath.fromPath(directory), project.getLocation());

        return project;
    }

    private static IProject importOnce(Path directory) throws Exception {
        IWorkspace workspace = ResourcesPlugin.getWorkspace();
        String name = directory.getFileName() + "-" + PROJECTS.incrementAndGet();
        Path file = directory.resolve(".project");
        IProjectDescription description = Files.exists(file)
            ? workspace.loadProjectDescription(IPath.fromPath(file))
            : workspace.newProjectDescription(name);

        description.setName(name);
        description.setLocation(IPath.fromPath(directory));

        IProject project = workspace.getRoot().getProject(name);

        workspace.run(monitor -> {
            project.create(description, null);
            project.open(null);
        }, null);

        return project;
    }

    static ITextEditor open(IProject project, String path) throws Exception {
        IFile file = project.getFile(path);

        file.refreshLocal(IResource.DEPTH_ZERO, null);
        assertTrue(file.exists(), path);

        return onUiThread(() -> (ITextEditor) IDE.openEditor(page(), file));
    }

    static ITextEditor openWith(IProject project, String path, String editorId) throws Exception {
        return onUiThread(
            () -> (ITextEditor) page().openEditor(
                new FileEditorInput(project.getFile(path)),
                editorId,
                true,
                IWorkbenchPage.MATCH_ID | IWorkbenchPage.MATCH_INPUT
            )
        );
    }

    /** Opens a file where LSP4E could connect it to a server, whatever the default editor is. */
    static ITextEditor openInGenericEditor(IProject project, String path) throws Exception {
        return onUiThread(() -> (ITextEditor) IDE.openEditor(page(), project.getFile(path), genericEditor()));
    }

    /** Opens a file as File > Open File does. */
    static ITextEditor openFromOutside(Path file) throws Exception {
        return onUiThread(() -> (ITextEditor) IDE.openEditor(page(), file.toUri(), genericEditor(), true));
    }

    static String genericEditor() {
        return "org.eclipse.ui.genericeditor.GenericEditor";
    }

    static IWorkbenchPage page() {
        return PlatformUI.getWorkbench().getWorkbenchWindows()[0].getActivePage();
    }

    static ITextEditor active() throws Exception {
        return onUiThread(() -> page().getActiveEditor() instanceof ITextEditor editor ? editor : null);
    }

    static void save(ITextEditor editor) throws Exception {
        onUiThread(() -> {
            editor.doSave(new NullProgressMonitor());

            return null;
        });
        assertFalse(onUiThread(editor::isDirty), "the text is saved");
    }

    static boolean isHeldInMemory(IFile file) {
        return FileBuffers.getTextFileBufferManager()
            .getTextFileBuffer(file.getFullPath(), LocationKind.IFILE) != null;
    }

    static void close(ITextEditor editor) throws Exception {
        onUiThread(() -> page().closeEditor(editor, false));
    }

    static IDocument document(ITextEditor editor) {
        return editor.getDocumentProvider().getDocument(editor.getEditorInput());
    }

    /** Replaces a text that the document holds once, and does not save. */
    static void replace(ITextEditor editor, String before, String after) throws Exception {
        onUiThread(() -> {
            document(editor).replace(offset(editor, before), before.length(), after);

            return null;
        });
        assertTrue(onUiThread(editor::isDirty), "the text is not saved");
    }

    /** Where a text starts that the document holds once. */
    static int offset(ITextEditor editor, String text) {
        String all = document(editor).get();
        int offset = all.indexOf(text);

        assertTrue(offset >= 0 && offset == all.lastIndexOf(text), "the document holds once: " + text);

        return offset;
    }

    /** The errors that the editor shows, the ones of its file and its own ones. */
    static List<Mark> marks(ITextEditor editor) throws Exception {
        return onUiThread(() -> {
            IAnnotationModel model = editor.getDocumentProvider().getAnnotationModel(editor.getEditorInput());
            List<Mark> marks = new ArrayList<>();
            List<Annotation> annotations = new ArrayList<>();

            model.getAnnotationIterator().forEachRemaining(annotations::add);

            for (Annotation annotation : annotations) {
                Position position = model.getPosition(annotation);

                if (annotation.getType().equals("org.eclipse.ui.workbench.texteditor.error") && position != null) {
                    marks.add(mark(document(editor), position));
                }
            }

            marks.sort(Comparator.comparing(Mark::line));

            return marks;
        });
    }

    private static Mark mark(IDocument document, Position position) throws BadLocationException {
        return new Mark(
            document.getLineOfOffset(position.getOffset()),
            document.get(position.getOffset(), position.getLength())
        );
    }

    /** Waits until the editor shows exactly these errors. */
    static void waitForMarks(ITextEditor editor, Mark... marks) throws Exception {
        waitUntil(
            "the marks are " + List.of(marks),
            () -> marks(editor).equals(List.of(marks)),
            () -> marks(editor) + ". " + WorkbenchTest.serverState()
        );
    }

    /**
     * Presses F3 on a word that the text holds once. It does not wait, because
     * Eclipse shows a dialog when there is nothing to open.
     */
    static void openDeclaration(ITextEditor editor, String word) throws Exception {
        IHandlerService handlers = onUiThread(() -> {
            editor.selectAndReveal(offset(editor, word) + 1, 0);

            return editor.getSite().getService(IHandlerService.class);
        });

        Display.getDefault().asyncExec(() -> {
            try {
                handlers.executeCommand("org.eclipse.ui.edit.text.open.hyperlink", null);
            } catch (CommandException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    static ITextSelection selection(ITextEditor editor) throws Exception {
        return onUiThread(() -> (ITextSelection) editor.getSelectionProvider().getSelection());
    }

    /** The links that the editor shows. */
    static List<ICodeMining> links(ITextEditor editor) throws Exception {
        return onUiThread(() -> {
            ISourceViewer viewer = (ISourceViewer) editor.getAdapter(ITextViewer.class);
            List<Annotation> annotations = new ArrayList<>();
            List<ICodeMining> links = new ArrayList<>();

            viewer.getAnnotationModel().getAnnotationIterator().forEachRemaining(annotations::add);

            for (Annotation annotation : annotations) {
                if (annotation.getClass().getSimpleName().equals("CodeMiningLineHeaderAnnotation")) {
                    Field codeMinings = annotation.getClass().getDeclaredField("fMinings");

                    codeMinings.setAccessible(true);
                    ((List<?>) codeMinings.get(annotation)).stream()
                        .map(ICodeMining.class::cast)
                        .filter(codeMining -> LINK.equals(codeMining.getLabel()))
                        .forEach(links::add);
                }
            }

            return links;
        });
    }

    static ICodeMining waitForLink(ITextEditor repository) throws Exception {
        waitUntil("there is one link", () -> links(repository).size() == 1, () -> links(repository));

        return links(repository).get(0);
    }

    static void click(ICodeMining link) throws Exception {
        onUiThread(() -> {
            link.getAction().accept(null);

            return null;
        });
    }

    /** The texts of each open dialog. */
    static List<String> dialogs() throws Exception {
        return onUiThread(() -> dialogShells().stream().map(Ide::text).toList());
    }

    static void closeDialogs() throws Exception {
        onUiThread(() -> {
            dialogShells().forEach(Shell::close);

            return null;
        });
    }

    private static List<Shell> dialogShells() {
        return Arrays.stream(Display.getCurrent().getShells())
            .filter(shell -> shell.isVisible() && shell.getData() instanceof Dialog)
            .toList();
    }

    private static String text(Control control) {
        StringBuilder text = new StringBuilder(switch (control) {
            case Shell shell -> shell.getText() + "\n";
            case Label label -> label.getText() + "\n";
            case Text field -> field.getText() + "\n";
            default -> "";
        });

        if (control instanceof Composite composite) {
            for (Control child : composite.getChildren()) {
                text.append(text(child));
            }
        }

        return text.toString();
    }

    static <T> T onUiThread(Callable<T> action) throws Exception {
        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Display.getDefault().syncExec(() -> {
            try {
                result.set(action.call());
            } catch (Throwable e) {
                failure.set(e);
            }
        });

        switch (failure.get()) {
            case null -> {
                return result.get();
            }
            case Exception e -> throw e;
            case Throwable e -> throw (Error) e;
        }
    }

    static void waitUntil(String what, Callable<Boolean> condition) throws Exception {
        waitUntil(what, condition, () -> "");
    }

    /** @param state what the failure tells beside the condition */
    static void waitUntil(String what, Callable<Boolean> condition, Callable<?> state) throws Exception {
        long end = System.nanoTime() + TIME_LIMIT_SECONDS * 1_000_000_000L;

        while (!condition.call()) {
            if (System.nanoTime() > end) {
                throw new AssertionError("Not true: %s. Instead: %s".formatted(what, state.call()));
            }

            Thread.sleep(50);
        }
    }
}
