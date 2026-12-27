package org.sqlcj.eclipse;

import org.eclipse.core.runtime.FileLocator;
import org.eclipse.core.runtime.Platform;
import org.eclipse.lsp4e.server.ProcessStreamConnectionProvider;
import org.eclipse.lsp4j.jsonrpc.messages.Message;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseMessage;
import org.eclipse.lsp4j.services.LanguageServer;
import org.osgi.framework.FrameworkUtil;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FilterInputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** One start of the server's process. LSP4E creates another one for each start. */
public final class SqlcjServer extends ProcessStreamConnectionProvider {

    /**
     * Why there is no server: it did not start, or ended before its first
     * answer. Null while nothing is known to be wrong. LSP4E would start it
     * again with every request.
     */
    private static volatile String failure;

    private volatile boolean answered;
    private volatile boolean stopped;

    /** Whether starting a server is useless until the settings change. */
    static boolean hasFailed() {
        return failure != null;
    }

    /** Lets the next start try again. */
    static void forgetFailure() {
        failure = null;
    }

    @Override
    public void start() throws IOException {
        if (failure != null) {
            throw new IOException(failure);
        }

        try {
            startProcess();
        } catch (IOException e) {
            failure = e.getMessage();
            waitForDialog();
            throw e;
        }
    }

    /**
     * LSP4E 0.19.7 starts the job that shows the failure right after it has asked
     * for the server, and not at all when the server has failed by then.
     */
    private static void waitForDialog() {
        try {
            Thread.sleep(200);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void startProcess() throws IOException {
        // This server knows nothing of the marks of a former one that was killed.
        Marks.deleteAll();

        Settings settings = Settings.read();
        // Never a JRE of the workspace, JAVA_HOME, or PATH: only the user and Eclipse
        // decide what runs.
        String home = settings.jdk().isEmpty() ? System.getProperty("java.home") : settings.jdk();
        Path java = Path.of(home, "bin", Platform.OS.isWindows() ? "java.exe" : "java");

        if (!java.isAbsolute() || !Files.isRegularFile(java)) {
            throw new IOException("There is no Java in %s. Correct the JDK in the preferences of sqlcj.".formatted(home));
        }

        File directory = FileLocator.getBundleFileLocation(FrameworkUtil.getBundle(SqlcjServer.class))
            .map(bundle -> new File(bundle, "server"))
            .orElseThrow(() -> new IOException("The plugin has no directory"));
        String jar = settings.serverJar().isEmpty()
            ? new File(directory, "sqlcj-language-server.jar").getPath()
            : settings.serverJar();

        setCommands(List.of(java.toString(), "-jar", jar));
        setWorkingDirectory(directory.getPath());
        super.start();
    }

    @Override
    protected ProcessBuilder createProcessBuilder() {
        return super.createProcessBuilder().redirectError(ProcessBuilder.Redirect.PIPE);
    }

    @Override
    public void handleMessage(Message message, LanguageServer server, URI root) {
        if (message instanceof ResponseMessage && !answered) {
            answered = true;
            // LSP4E 0.19.7 can lose the open files when it is asked for the server during a
            // start.
            Server.connectEditors();
        }
    }

    @Override
    public void stop() {
        stopped = true;
        super.stop();
    }

    @Override
    public InputStream getInputStream() {
        return new FilterInputStream(super.getInputStream()) {

            @Override
            public int read() throws IOException {
                int next = super.read();

                if (next == -1) {
                    rememberFailure();
                }

                return next;
            }
        };
    }

    @Override
    public OutputStream getOutputStream() {
        return new FilterOutputStream(super.getOutputStream()) {

            @Override
            public void write(byte[] bytes, int offset, int length) throws IOException {
                try {
                    out.write(bytes, offset, length);
                } catch (IOException e) {
                    throw explained(e);
                }
            }

            @Override
            public void flush() throws IOException {
                try {
                    out.flush();
                } catch (IOException e) {
                    throw explained(e);
                }
            }
        };
    }

    /** LSP4E shows what this stream has when the server ends before its first answer. */
    @Override
    public InputStream getErrorStream() {
        return !answered && failure != null
            ? new ByteArrayInputStream(failure.getBytes(Charset.defaultCharset()))
            : super.getErrorStream();
    }

    /**
     * What the server said before it ended. The exception for its closed stream
     * is no cause of it, because LSP4E shows the text of the innermost cause.
     */
    private IOException explained(IOException e) {
        rememberFailure();

        return !answered && failure != null ? new IOException(failure) : e;
    }

    private synchronized void rememberFailure() {
        if (answered || stopped || failure != null) {
            return;
        }

        Process process = getProcess();

        try {
            if (process.waitFor(5, TimeUnit.SECONDS)) {
                String output = new String(process.getErrorStream().readAllBytes(), Charset.defaultCharset()).strip();

                failure = output.isEmpty()
                    ? "The server ended with the exit value %d.".formatted(process.exitValue())
                    : output;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException e) {
            failure = e.toString();
        }
    }
}
