package org.sqlcj.eclipse.tests;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.runtime.preferences.InstanceScope;
import org.eclipse.ui.texteditor.ITextEditor;
import org.junit.jupiter.api.Test;
import org.sqlcj.eclipse.tests.Ide.Mark;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** When the server starts, and when it does not. */
class ServerStartTest extends WorkbenchTest {

    @Test
    void nothingOfSqlcjStartsNothing() throws Exception {
        Path directory = Files.createDirectories(this.directory.resolve("project/repositories"));

        Files.writeString(directory.resolveSibling("users.sql"), "SELECT * FROM missing;\n");
        Files.writeString(directory.resolve("OrderRepository.java"), """
            package repositories;

            public class OrderRepository {

                public void findUserByEmail(String email) {
                }
            }
            """);

        IProject project = Ide.importProject(directory.getParent());
        ITextEditor repository = Ide.open(project, "repositories/OrderRepository.java");
        ITextEditor queries = Ide.openInGenericEditor(project, "users.sql");

        Thread.sleep(LONG_ENOUGH);
        assertEquals(List.of(), Ide.links(repository));
        assertEquals(List.of(), Ide.marks(queries));
        assertEquals(0, starts());
    }

    @Test
    void configurationAppearsLater() throws Exception {
        Path directory = copySample("project");

        Files.move(directory.resolve("sqlcj.yaml"), directory.resolve("later.yaml"));

        IProject project = Ide.importProject(directory);
        ITextEditor queries = Ide.openInGenericEditor(project, QUERIES);

        Ide.replace(queries, "WHERE email", "WHERE emial");
        Thread.sleep(LONG_ENOUGH);
        assertEquals(List.of(), Ide.marks(queries));
        assertEquals(0, starts());

        Files.move(directory.resolve("later.yaml"), directory.resolve("sqlcj.yaml"));
        project.refreshLocal(IResource.DEPTH_INFINITE, null);
        Ide.waitForMarks(queries, new Mark(3, "emial"));
        assertClearsMark(queries);
        assertOneServer();
    }

    @Test
    void linkStartsStoppedServer() throws Exception {
        IProject project = Ide.importProject(generateSample("project"));
        ITextEditor queries = Ide.open(project, QUERIES);
        ITextEditor repository = Ide.open(project, REPOSITORY);

        assertMarksWord(queries);
        Ide.waitForLink(repository);
        Ide.close(queries);
        Ide.waitUntil("the server has stopped", () -> servers().isEmpty());

        assertLeadsToQuery(repository, QUERY);
        assertEquals(1, servers().size());
    }

    @Test
    void killedServerStartsAgain() throws Exception {
        ITextEditor queries = Ide.open(Ide.importProject(copySample("project")), QUERIES);

        assertMarksWord(queries);
        servers().get(0).destroyForcibly();
        Ide.waitUntil("the server is gone", () -> servers().isEmpty());

        // The next server does not know the mark of the former one.
        Ide.replace(queries, "WHERE emial", "WHERE email");
        Ide.waitUntil("the server runs again", () -> servers().size() == 1);
        Ide.waitForMarks(queries);

        assertMarksWord(queries);
        assertEquals(1, servers().size());
    }

    @Test
    void projectAndWorkspaceCannotNameServer() throws Exception {
        Path foreign = foreignJdk("foreignJdk", "foreign");
        Path jar = Files.writeString(directory.resolve("foreign.jar"), "not a JAR");
        Path project = copySample("project");
        Path settings = Files.createDirectories(project.resolve(".settings"));
        var workspace = InstanceScope.INSTANCE.getNode("org.sqlcj.eclipse");

        Files.writeString(
            settings.resolve("org.sqlcj.eclipse.prefs"),
            "eclipse.preferences.version=1\njdk=%s\nserverJar=%s\n".formatted(foreign, jar).replace('\\', '/')
        );
        workspace.put("jdk", foreign.toString());
        workspace.put("serverJar", jar.toString());

        try {
            // As installed, without the JDK of the other tests.
            setJdk(null);
            assertMarksWord(Ide.open(Ide.importProject(project), QUERIES));
            assertEquals(1, servers().size());
            assertEquals(0, lines("foreign"));
        } finally {
            workspace.clear();
        }
    }
}
