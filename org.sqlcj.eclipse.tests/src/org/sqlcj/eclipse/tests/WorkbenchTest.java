package org.sqlcj.eclipse.tests;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.FileLocator;
import org.eclipse.core.runtime.ILogListener;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.Platform;
import org.eclipse.core.runtime.preferences.ConfigurationScope;
import org.eclipse.lsp4e.LSPEclipseUtils;
import org.eclipse.lsp4e.LanguageServerWrapper;
import org.eclipse.lsp4e.LanguageServiceAccessor;
import org.eclipse.ui.texteditor.ITextEditor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Field;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A test in the workbench with the real server. Every test starts with an empty
 * workspace, without a server, and with a JDK that records each start.
 */
abstract class WorkbenchTest {

    static final String QUERIES = "db/users.sql";
    static final String SCHEMA = "db/schema.sql";
    static final String QUERY = "FindUserByEmail";
    static final String REPOSITORY = "target/generated-sources/sqlcj/com/example/app/db/repositories/UserRepository.java";

    /** Longer than a first mark takes, the start of the server included. */
    static final int LONG_ENOUGH = 8_000;

    static final boolean WINDOWS = Platform.OS.isWindows();

    private static final String PLUGIN = "org.sqlcj.eclipse";

    @TempDir
    Path directory;

    /** The JDK that the plugin has at the start of each test. */
    Path jdk;

    private final List<IStatus> errors = new CopyOnWriteArrayList<>();
    private final ILogListener log = (status, plugin) -> {
        if (status.getSeverity() == IStatus.ERROR) {
            errors.add(status);
        }
    };

    @BeforeEach
    void prepare() throws Exception {
        Platform.addLogListener(log);
        jdk = recordingJdk("starts");
        setJdk(jdk);
    }

    @AfterEach
    void cleanUp() throws Exception {
        Ide.closeDialogs();
        Ide.onUiThread(() -> Ide.page().closeAllEditors(false));

        for (IProject project : ResourcesPlugin.getWorkspace().getRoot().getProjects()) {
            project.delete(false, true, null);
        }

        LanguageServiceAccessor.clearStartedServers();
        Ide.waitUntil("the server has stopped", () -> servers().isEmpty());
        ConfigurationScope.INSTANCE.getNode(PLUGIN).clear();
        Platform.removeLogListener(log);
        assertEquals(
            List.of(),
            errors.stream().filter(error -> error.getPlugin().equals(PLUGIN)).toList(),
            "the plugin has logged no error"
        );
    }

    /** What the log has got since the start of the test. */
    List<IStatus> errors() {
        return errors;
    }

    /** A JDK that writes a line for each start and then runs the one of the tests. */
    Path recordingJdk(String record) throws Exception {
        Path java = Path.of(System.getProperty("java.home"), "bin", WINDOWS ? "java.exe" : "java");

        return WINDOWS
            ? WindowsJava.create(createJdk(), directory.resolve(record), java)
            : createJdk("""
                #!/bin/sh
                echo started >> '%s'
                exec '%s' "$@"
                """.formatted(directory.resolve(record), java));
    }

    /** A JDK that only writes a line for each start. */
    Path foreignJdk(String record) throws Exception {
        return WINDOWS
            ? WindowsJava.create(createJdk(), directory.resolve(record), null)
            : createJdk("#!/bin/sh\necho started >> '%s'\n".formatted(directory.resolve(record)));
    }

    /**
     * Not in the directory of the test, which JUnit deletes: Windows can refuse to
     * delete a program that has just ended.
     */
    private static Path createJdk() throws IOException {
        return Files.createTempDirectory("jdk");
    }

    private static Path createJdk(String script) throws IOException {
        Path home = createJdk();
        Path java = Files.createDirectory(home.resolve("bin")).resolve("java");

        Files.writeString(java, script);
        Files.setPosixFilePermissions(java, PosixFilePermissions.fromString("rwx------"));

        return home;
    }

    static void setJdk(Path jdk) {
        ConfigurationScope.INSTANCE.getNode(PLUGIN).put("jdk", jdk == null ? "" : jdk.toString());
    }

    /** How often a server was started. */
    int starts() throws IOException {
        return lines("starts");
    }

    int lines(String record) throws IOException {
        Path file = directory.resolve(record);

        return Files.exists(file) ? Files.readAllLines(file).size() : 0;
    }

    /** The running servers. Windows tells only the program of a process, and no other child is a Java. */
    static List<ProcessHandle> servers() {
        return ProcessHandle.current()
            .children()
            .filter(
                process -> WINDOWS
                    ? process.info().command().orElse("").endsWith("java.exe")
                    : process.info().commandLine().orElse("").contains("sqlcj-language-server.jar")
            )
            .toList();
    }

    /** What a failure tells when the server has not done its work. */
    static String serverState() throws Exception {
        StringBuilder state = new StringBuilder(
            "Running %s, the plugin remembers the failure %s and waits for the start %s"
                .formatted(servers(), pluginField("SqlcjServer", "failure"), pluginField("Server", "started"))
        );

        for (LanguageServerWrapper server : LanguageServiceAccessor.getStartedWrappers(null, false)) {
            Field documents = LanguageServerWrapper.class.getDeclaredField("connectedDocuments");

            documents.setAccessible(true);
            state.append(", LSP4E has an ")
                .append(server.isActive() ? "active" : "inactive")
                .append(" server with ")
                .append(((Map<?, ?>) documents.get(server)).keySet());
        }

        return state.toString();
    }

    private static Object pluginField(String type, String name) throws Exception {
        Field field = Platform.getBundle(PLUGIN).loadClass(PLUGIN + "." + type).getDeclaredField(name);

        field.setAccessible(true);

        return field.get(null);
    }

    /**
     * LSP4E 0.19.7 can start the server twice when it is asked again during a
     * start. It then stops the first one.
     */
    void assertOneServer() throws Exception {
        Ide.waitUntil("one server runs", () -> servers().size() == 1, () -> servers());
        assertTrue(starts() == 1 || starts() == 2, starts() + " starts");
    }

    /** A copy of the sample project. */
    Path copySample(String path) throws IOException {
        Path sample = Path.of(System.getProperty("sqlcj.test.sample"));
        Path target = directory.resolve(path);

        Files.createDirectories(target.getParent());

        try (Stream<Path> files = Files.walk(sample)) {
            for (Path file : files.toList()) {
                Files.copy(file, target.resolve(sample.relativize(file).toString()));
            }
        }

        return target;
    }

    /** A copy of the sample project with its generated code. */
    Path generateSample(String path) throws Exception {
        Path project = copySample(path);
        Path plugin = FileLocator.getBundleFileLocation(Platform.getBundle(PLUGIN)).orElseThrow().toPath();
        Process process = new ProcessBuilder(
            Path.of(System.getProperty("java.home"), "bin", "java").toString(),
            "-cp",
            plugin.resolve("server/sqlcj-language-server.jar").toString(),
            "org.sqlcj.Main",
            "generate",
            "--config",
            project.resolve("sqlcj.yaml").toString()
        ).inheritIO().start();

        assertEquals(0, process.waitFor());

        return project;
    }

    /** Misspells the column of the query, and waits for the mark. */
    static void assertMarksWord(ITextEditor queries) throws Exception {
        waitUntilConnected(queries);
        Ide.replace(queries, "WHERE email", "WHERE emial");
        Ide.waitForMarks(queries, new Ide.Mark(3, "emial"));
    }

    static void assertClearsMark(ITextEditor queries) throws Exception {
        waitUntilConnected(queries);
        Ide.replace(queries, "WHERE emial", "WHERE email");
        Ide.waitForMarks(queries);
    }

    /**
     * LSP4E first sends the text of an opened file and then listens for changes. A
     * change between the two gets lost, and only the next one sends the text
     * again. A user is not that fast, but a test is.
     */
    static void waitUntilConnected(ITextEditor editor) throws Exception {
        URI uri = LSPEclipseUtils.toUri(Ide.document(editor));

        Ide.waitUntil(
            "the server has the file",
            () -> LanguageServiceAccessor.getStartedWrappers(null, false)
                .stream()
                .anyMatch(server -> server.isConnectedTo(uri)),
            WorkbenchTest::serverState
        );
    }

    static void assertLeadsToQuery(ITextEditor repository, String query) throws Exception {
        Ide.click(Ide.waitForLink(repository));
        Ide.waitUntil(
            "the link leads to the query",
            () -> Ide.active() != repository && Ide.selection(Ide.active()).getText().equals(query),
            () -> Ide.active().getTitle() + ": " + Ide.selection(Ide.active())
        );
    }
}
