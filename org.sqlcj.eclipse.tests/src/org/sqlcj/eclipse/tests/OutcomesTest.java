package org.sqlcj.eclipse.tests;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IProject;
import org.eclipse.jface.text.codemining.ICodeMining;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.ide.IDE;
import org.eclipse.ui.texteditor.ITextEditor;
import org.junit.jupiter.api.Test;
import org.sqlcj.eclipse.tests.Ide.Mark;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the plugin is for: the marks, and both ways between a query and its method. */
class OutcomesTest extends WorkbenchTest {

    private static final String DATA_TOOLS_EDITOR = "org.eclipse.datatools.sqltools.sqlscrapbook.SQLScrapbookEditor";

    @Test
    void marksWordUntilItIsCorrected() throws Exception {
        IProject project = Ide.importProject(copySample("project"));
        ITextEditor queries = Ide.open(project, QUERIES);
        String saved = Ide.document(queries).get();

        assertMarksWord(queries);

        Ide.replace(queries, "-- name", "\n\n-- name");
        Ide.waitForMarks(queries, new Mark(5, "emial"));

        assertClearsMark(queries);
        assertOneServer();

        Ide.close(queries);
        assertEquals(saved, Ide.document(Ide.open(project, QUERIES)).get(), "the unsaved text is gone");
    }

    @Test
    void marksWordAtSyntaxError() throws Exception {
        assertMarksInAddedQuery("SELECT *\nFROM users\nWHERE = :name;\n", new Mark(8, "="));
    }

    @Test
    void marksLineOfAnyOtherError() throws Exception {
        assertMarksInAddedQuery("SELECT *\nFROM usres;\n", new Mark(5, "-- name: FindUserByName :optional\n"));
    }

    private void assertMarksInAddedQuery(String sql, Mark mark) throws Exception {
        ITextEditor queries = Ide.open(Ide.importProject(copySample("project")), QUERIES);

        waitUntilConnected(queries);
        Ide.replace(
            queries,
            "WHERE email = :email;",
            "WHERE email = :email;\n\n-- name: FindUserByName :optional\n" + sql
        );
        Ide.waitForMarks(queries, mark);
    }

    @Test
    void queryLeadsToMethod() throws Exception {
        IProject project = Ide.importProject(generateSample("project"));
        ITextEditor queries = Ide.open(project, QUERIES);

        // The first mark tells that the server runs.
        assertMarksWord(queries);
        assertClearsMark(queries);
        assertLeadsToMethod(project, queries);

        Ide.replace(queries, "-- name", "-- Two lines\n-- more\n-- name");
        assertLeadsToMethod(project, queries);
    }

    private static void assertLeadsToMethod(IProject project, ITextEditor queries) throws Exception {
        ITextEditor repository = Ide.open(project, REPOSITORY);

        Ide.onUiThread(() -> {
            repository.selectAndReveal(0, 0);
            Ide.page().activate(queries);

            return null;
        });
        Ide.openDeclaration(queries, QUERY);
        Ide.waitUntil(
            "the query leads to its method",
            () -> Ide.active() == repository
                && Ide.selection(repository).getOffset() == Ide.offset(repository, "findUserByEmail(String email)"),
            () -> Ide.active().getTitle() + ": " + Ide.selection(Ide.active())
        );
    }

    @Test
    void methodLeadsToQuery() throws Exception {
        IProject project = Ide.importProject(generateSample("project"));
        ITextEditor queries = Ide.open(project, QUERIES);

        // The first mark tells that the server knows the unsaved text.
        assertMarksWord(queries);
        assertClearsMark(queries);
        Ide.replace(queries, "-- name", "-- Two lines\n-- more\n-- name");

        ITextEditor repository = Ide.open(project, REPOSITORY);
        ICodeMining link = Ide.waitForLink(repository);

        assertEquals(
            Ide.document(repository).getLineOfOffset(Ide.offset(repository, "findUserByEmail(String email)")),
            Ide.document(repository).getLineOfOffset(link.getPosition().getOffset())
        );
        assertLeadsToQuery(repository, QUERY);
        assertSame(queries, Ide.active());
        assertTrue(Ide.onUiThread(queries::isDirty), "the queries are still not saved");
        assertOneServer();
    }

    @Test
    void opensOnlyFilesOfSqlcjInAnotherEditorThanDataTools() throws Exception {
        assertEquals(
            DATA_TOOLS_EDITOR,
            Ide.onUiThread(() -> PlatformUI.getWorkbench().getEditorRegistry().getDefaultEditor("users.sql").getId())
        );

        IProject project = Ide.importProject(copySample("project"));
        IFile queries = project.getFile(QUERIES);

        assertEquals(Ide.genericEditor(), editor(queries));

        queries.setPersistentProperty(IDE.EDITOR_KEY, DATA_TOOLS_EDITOR);
        assertEquals(DATA_TOOLS_EDITOR, editor(queries));

        Path other = Files.createDirectories(directory.resolve("other"));

        Files.writeString(other.resolve("users.sql"), "SELECT 1;\n");
        assertEquals(DATA_TOOLS_EDITOR, editor(Ide.importProject(other).getFile("users.sql")));
    }

    private static String editor(IFile file) throws Exception {
        return Ide.onUiThread(() -> IDE.getEditorDescriptor(file, true, false).getId());
    }
}
