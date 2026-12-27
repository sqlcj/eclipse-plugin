package org.sqlcj.eclipse.tests;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IResource;
import org.eclipse.ui.IReusableEditor;
import org.eclipse.ui.part.FileEditorInput;
import org.eclipse.ui.texteditor.ITextEditor;
import org.junit.jupiter.api.Test;
import org.sqlcj.eclipse.tests.Ide.Mark;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Text that is not saved stays while its editor is open, whatever happens to the
 * server, and only then. Most files have a mark before they are opened, because
 * LSP4E then gives their text back too early.
 */
class UnsavedTextTest extends WorkbenchTest {

    @Test
    void settingsChange() throws Exception {
        IProject project = importMarkedProject();
        ITextEditor queries = openMarked(project);

        type(queries, "typed");
        changeJdk("otherStarts");
        assertKeepsText(queries, "typed");
        assertGoneAfterClosing(project.getFile(QUERIES), queries);
    }

    @Test
    void serverIsKilled() throws Exception {
        IProject project = importMarkedProject();
        ITextEditor queries = openMarked(project);

        type(queries, "typed");
        servers().get(0).destroyForcibly();
        Ide.waitUntil("the server is gone", () -> servers().isEmpty());
        type(queries, "more");
        Ide.waitUntil("the server runs again", () -> servers().size() == 1);
        assertKeepsText(queries, "more");
    }

    @Test
    void sameFileIsClosedInOuterProject() throws Exception {
        Path inner = copySample("outer/inner");
        IProject innerProject = Ide.importProject(inner);
        IProject outerProject = Ide.importProject(inner.getParent());

        ITextEditor outerQueries = Ide.open(outerProject, "inner/" + QUERIES);
        ITextEditor innerQueries = Ide.open(innerProject, QUERIES);

        // Longer than LSP4E waits before it connects a file.
        Thread.sleep(3_000);
        type(innerQueries, "typed");
        Ide.close(outerQueries);
        Thread.sleep(3_000);
        assertKeepsTextOnDisk(innerQueries, "typed");
    }

    @Test
    void discardedTextIsGone() throws Exception {
        IProject project = importMarkedProject();
        ITextEditor queries = openMarked(project);

        type(queries, "typed");
        assertGoneAfterClosing(project.getFile(QUERIES), queries);
        assertFalse(Ide.document(Ide.open(project, QUERIES)).get().contains("typed"));
    }

    @Test
    void fileIsRenamed() throws Exception {
        IProject project = importMarkedProject();
        ITextEditor queries = openMarked(project);
        IFile former = project.getFile(QUERIES);
        IFile renamed = project.getFile("db/accounts.sql");

        type(queries, "typed");
        former.move(renamed.getFullPath(), true, null);
        Ide.waitUntil(
            "the editor has the renamed file",
            () -> renamed.equals(Ide.onUiThread(() -> queries.getEditorInput().getAdapter(IFile.class)))
        );
        changeJdk("otherStarts");
        Thread.sleep(3_000);
        assertKeepsTextOnDisk(queries, "typed");
        assertGoneAfterClosing(renamed, queries);
        assertFalse(Ide.isHeldInMemory(former));
    }

    @Test
    void fileHasTwoEditors() throws Exception {
        IProject project = importMarkedProject();
        ITextEditor queries = openMarked(project);
        ITextEditor second = Ide.openWith(project, QUERIES, "org.eclipse.ui.DefaultTextEditor");

        type(second, "typed");
        changeJdk("otherStarts");
        assertKeepsText(queries, "typed");
        type(second, "more");
        Ide.close(queries);
        changeJdk("thirdStarts");
        assertKeepsText(second, "more");
        assertGoneAfterClosing(project.getFile(QUERIES), second);
    }

    @Test
    void editorGetsAnotherFile() throws Exception {
        IProject project = importMarkedProject();
        ITextEditor editor = Ide.open(project, SCHEMA);

        Ide.onUiThread(() -> {
            ((IReusableEditor) editor).setInput(new FileEditorInput(project.getFile(QUERIES)));

            return null;
        });
        Ide.waitForMarks(editor, new Mark(3, "emial"));
        assertNotHeld(project.getFile(SCHEMA));
        type(editor, "typed");
        changeJdk("otherStarts");
        assertKeepsText(editor, "typed");
        assertGoneAfterClosing(project.getFile(QUERIES), editor);
    }

    /** The sample project with an error on disk, which the server marks while only the schema is open. */
    private IProject importMarkedProject() throws Exception {
        Path directory = copySample("project");

        saveError(directory);

        IProject project = Ide.importProject(directory);

        Ide.open(project, SCHEMA);
        waitForMarker(project);

        return project;
    }

    private static void saveError(Path project) throws Exception {
        Path queries = project.resolve(QUERIES);

        Files.writeString(queries, Files.readString(queries).replace("WHERE email", "WHERE emial"));
    }

    private void waitForMarker(IProject project) throws Exception {
        Ide.waitUntil(
            "the closed file is marked",
            () -> markers(project) == 1,
            () -> markers(project) + " marks, " + starts() + " starts. " + serverState()
        );
    }

    private static int markers(IProject project) throws Exception {
        return project.findMarkers("org.sqlcj.eclipse.error", true, IResource.DEPTH_INFINITE).length;
    }

    /** Opens the marked file, and waits until the server has it. */
    private static ITextEditor openMarked(IProject project) throws Exception {
        ITextEditor queries = Ide.open(project, QUERIES);

        Ide.waitForMarks(queries, new Mark(3, "emial"));
        type(queries, "mail");
        Ide.waitForMarks(queries, new Mark(3, "mail"));

        return queries;
    }

    /** Replaces the name of the column. */
    private static void type(ITextEditor editor, String word) throws Exception {
        String text = Ide.document(editor).get();
        int start = text.indexOf("WHERE ");

        Ide.replace(editor, text.substring(start, text.indexOf(" = :email")), "WHERE " + word);
    }

    /** Lets another Java run the server, and waits until it does. */
    private void changeJdk(String record) throws Exception {
        Path jdk = recordingJdk(record);

        try (Preferences preferences = Preferences.open()) {
            preferences.setJdk(jdk.toString());
            preferences.apply();
        }

        Ide.waitUntil("only the other Java runs a server", () -> lines(record) > 0 && servers().size() == 1);
    }

    /** The restarted server has got the text, and the editor has it and can save it. */
    private static void assertKeepsText(ITextEditor editor, String word) throws Exception {
        Ide.waitUntil(
            "the word is marked, or the text is lost",
            () -> Ide.document(editor) == null
                || Ide.marks(editor).size() == 1 && Ide.marks(editor).get(0).text().equals(word),
            () -> Ide.marks(editor)
        );
        assertKeepsTextOnDisk(editor, word);
    }

    private static void assertKeepsTextOnDisk(ITextEditor editor, String word) throws Exception {
        assertNotNull(Ide.document(editor), "the editor has its text");
        assertTrue(Ide.document(editor).get().contains("WHERE " + word + " ="), Ide.document(editor).get());
        Ide.save(editor);

        Path file = Ide.onUiThread(() -> editor.getEditorInput().getAdapter(IFile.class)).getLocation().toPath();

        assertEquals(Ide.document(editor).get(), Files.readString(file));
    }

    private static void assertGoneAfterClosing(IFile file, ITextEditor editor) throws Exception {
        Ide.replace(editor, "SELECT *", "SELECT discarded");
        Ide.close(editor);
        assertNotHeld(file);
    }

    private static void assertNotHeld(IFile file) throws Exception {
        Ide.waitUntil("the file is not held in memory", () -> !Ide.isHeldInMemory(file));
    }
}
