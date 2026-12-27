package org.sqlcj.eclipse.tests;

import org.eclipse.core.resources.IProject;
import org.eclipse.ui.texteditor.ITextEditor;
import org.junit.jupiter.api.Test;
import org.sqlcj.eclipse.tests.Ide.Mark;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** One server runs for the workspace, and each error is marked once. */
class OneServerTest extends WorkbenchTest {

    @Test
    void repositoryIsOpenedFirst() throws Exception {
        IProject project = Ide.importProject(generateSample("project"));
        ITextEditor repository = Ide.open(project, REPOSITORY);

        Ide.waitForLink(repository);

        ITextEditor queries = Ide.open(project, QUERIES);

        assertMarksWord(queries);
        assertChangeOnDiskIsSeen(project, queries);
        assertOneServer();
    }

    @Test
    void severalFilesAreOpenedAtOnce() throws Exception {
        IProject project = Ide.importProject(generateSample("project"));
        ITextEditor[] editors = Ide.onUiThread(
            () -> new ITextEditor[] {
                Ide.open(project, SCHEMA),
                Ide.open(project, "sqlcj.yaml"),
                Ide.open(project, REPOSITORY),
                Ide.open(project, QUERIES)
            }
        );

        assertMarksWord(editors[3]);
        Ide.waitForLink(editors[2]);
        assertOneServer();
    }

    @Test
    void secondProjectIsImportedWhileServerRuns() throws Exception {
        ITextEditor first = Ide.open(Ide.importProject(copySample("first")), QUERIES);

        assertMarksWord(first);

        IProject secondProject = Ide.importProject(copySample("second"));
        ITextEditor second = Ide.open(secondProject, QUERIES);

        assertMarksWord(second);
        assertChangeOnDiskIsSeen(secondProject, second);
        Ide.waitForMarks(first, new Mark(3, "emial"));
        assertClearsMark(first);
        assertOneServer();
    }

    /** The schema of the project loses the column that the correct query needs. */
    private static void assertChangeOnDiskIsSeen(IProject project, ITextEditor queries) throws Exception {
        assertClearsMark(queries);

        Path schema = project.getLocation().toPath().resolve(SCHEMA);

        Files.writeString(schema, Files.readString(schema).replace("email", "mail "));
        project.refreshLocal(IProject.DEPTH_INFINITE, null);
        Ide.waitForMarks(queries, new Mark(3, "email"));
    }

    @Test
    void projectIsInsideAnotherOne() throws Exception {
        Path inner = copySample("outer/inner");
        IProject innerProject = Ide.importProject(inner);

        Ide.importProject(directory.resolve("outer"));

        ITextEditor queries = Ide.open(innerProject, QUERIES);

        assertMarksWord(queries);
        assertClearsMark(queries);
        assertOneServer();
    }

    @Test
    void settingsChangeWhileServerRuns() throws Exception {
        IProject project = Ide.importProject(generateSample("project"));
        ITextEditor queries = Ide.open(project, QUERIES);

        assertMarksWord(queries);

        Path other = recordingJdk("otherJdk", "otherStarts");

        try (Preferences preferences = Preferences.open()) {
            preferences.setJdk(other.toString());
            preferences.apply();
        }

        int former = starts();

        Ide.waitUntil("only the other Java runs a server", () -> lines("otherStarts") > 0 && servers().size() == 1);
        assertClearsMark(queries);
        assertMarksWord(queries);
        assertEquals(former, starts());
        assertTrue(lines("otherStarts") <= 2, lines("otherStarts") + " starts");
    }
}
