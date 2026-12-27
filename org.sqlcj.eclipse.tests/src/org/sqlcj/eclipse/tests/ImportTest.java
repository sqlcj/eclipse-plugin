package org.sqlcj.eclipse.tests;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IResource;
import org.eclipse.ui.texteditor.ITextEditor;
import org.junit.jupiter.api.Test;
import org.sqlcj.eclipse.tests.Ide.Mark;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** An error that was marked before its project came into the workspace. */
class ImportTest extends WorkbenchTest {

    @Test
    void fileIsOpenedFromOutside() throws Exception {
        Path directory = copySample("project");
        ITextEditor outside = Ide.openFromOutside(directory.resolve(QUERIES));

        assertMarksWord(outside);

        IProject project = Ide.importProject(directory);

        // LSP4E disconnects this editor, so nothing would correct its mark.
        Ide.waitForMarks(outside);
        Ide.replace(outside, "WHERE emial", "WHERE email");
        Thread.sleep(3_000);
        Ide.waitForMarks(outside);
        assertEquals(0, markers(project));

        Ide.close(outside);

        ITextEditor inside = Ide.open(project, QUERIES);

        assertMarksWord(inside);
        assertClearsMark(inside);
        // LSP4E may have stopped the first one meanwhile, because no file was connected.
        assertEquals(1, servers().size());

        String saved = Files.readString(directory.resolve(QUERIES));

        Ide.replace(inside, "SELECT *", "SELECT discarded");
        Ide.close(inside);
        assertEquals(saved, Ide.document(Ide.open(project, QUERIES)).get(), "the discarded text is gone");
    }

    @Test
    void unrelatedProjectsAreImported() throws Exception {
        ITextEditor outside = Ide.openFromOutside(copySample("project").resolve(QUERIES));

        assertMarksWord(outside);
        // For new SQL files, the server would soon send the mark again.
        assertMarkStaysAfterImport(Files.createDirectory(directory.resolve("empty")), outside);
        assertMarkStaysAfterImport(copySample("unrelated"), outside);
        assertClearsMark(outside);
    }

    private static void assertMarkStaysAfterImport(Path project, ITextEditor editor) throws Exception {
        Ide.importProject(project);

        for (long end = System.nanoTime() + 3_000_000_000L; System.nanoTime() < end; Thread.sleep(10)) {
            assertEquals(List.of(new Mark(3, "emial")), Ide.marks(editor));
        }
    }

    @Test
    void innerProjectIsImportedLater() throws Exception {
        Path inner = copySample("outer/inner");
        IProject outerProject = Ide.importProject(inner.getParent());
        ITextEditor queries = Ide.open(outerProject, "inner/" + QUERIES);

        assertMarksWord(queries);

        IProject innerProject = Ide.importProject(inner);

        // Time for a second mark.
        Thread.sleep(3_000);
        assertEquals(1, markers(innerProject) + markers(outerProject));
        Ide.waitForMarks(queries, new Mark(3, "emial"));
        assertClearsMark(queries);
        assertEquals(0, markers(innerProject) + markers(outerProject));
        assertOneServer();
    }

    private static int markers(IProject project) throws Exception {
        return project.findMarkers("org.sqlcj.eclipse.error", true, IResource.DEPTH_INFINITE).length;
    }
}
