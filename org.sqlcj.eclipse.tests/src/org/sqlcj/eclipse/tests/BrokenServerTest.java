package org.sqlcj.eclipse.tests;

import org.eclipse.jface.dialogs.ErrorDialog;
import org.eclipse.ui.texteditor.ITextEditor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.sqlcj.eclipse.tests.Ide.Mark;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A server that cannot run, and its correction. */
class BrokenServerTest extends WorkbenchTest {

    private boolean automated;

    /** Tycho starts the tests in a mode that hides the dialogs for errors. */
    @BeforeEach
    void showErrors() {
        automated = ErrorDialog.AUTOMATED_MODE;
        ErrorDialog.AUTOMATED_MODE = false;
    }

    /** Not only resets the settings: the plugin also forgets the failure. */
    @AfterEach
    void resetSettings() throws Exception {
        Ide.closeDialogs();
        ErrorDialog.AUTOMATED_MODE = automated;
        changeSettings("", "");
    }

    @Test
    void corruptJarIsShownOnceAndCanBeCorrected() throws Exception {
        Path jar = Files.writeString(directory.resolve("corrupt.jar"), "not a JAR");
        String jdk = directory.resolve("jdk").toString();

        changeSettings(jdk, jar.toString());

        ITextEditor queries = Ide.open(Ide.importProject(copySample("project")), QUERIES);

        assertShowsOnce("Invalid or corrupt jarfile " + jar);

        Ide.replace(queries, "WHERE email", "WHERE emial");
        Ide.openDeclaration(queries, QUERY);
        Thread.sleep(LONG_ENOUGH);
        assertTrue(starts() <= 2, starts() + " starts");
        assertTrue(errors().size() < 20, errors().size() + " errors in the log");
        // Eclipse only says that F3 found nothing.
        assertTrue(Ide.dialogs().stream().noneMatch(text -> text.contains("jarfile")));
        Ide.closeDialogs();

        changeSettings(jdk, "");
        Ide.waitForMarks(queries, new Mark(3, "emial"));
        assertEquals(1, servers().size());
    }

    @Test
    void directoryWithoutJavaIsShownWhileServerRuns() throws Exception {
        ITextEditor queries = Ide.open(Ide.importProject(copySample("project")), QUERIES);
        Path empty = Files.createDirectory(directory.resolve("empty"));

        assertMarksWord(queries);

        changeSettings(empty.toString(), "");
        assertShowsOnce("There is no Java in " + empty);

        changeSettings(directory.resolve("jdk").toString(), "");
        assertClearsMark(queries);
        assertMarksWord(queries);
    }

    private static void changeSettings(String jdk, String serverJar) throws Exception {
        try (Preferences preferences = Preferences.open()) {
            preferences.setJdk(jdk);
            preferences.setServerJar(serverJar);
            preferences.apply();
        }
    }

    private static void assertShowsOnce(String text) throws Exception {
        Ide.waitUntil("there is a dialog", () -> !Ide.dialogs().isEmpty());

        List<String> dialogs = Ide.dialogs();

        assertEquals(1, dialogs.size(), dialogs.toString());
        assertTrue(dialogs.get(0).contains(text), dialogs.toString());
        Ide.closeDialogs();
    }
}
