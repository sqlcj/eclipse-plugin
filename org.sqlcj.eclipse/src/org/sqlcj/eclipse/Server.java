package org.sqlcj.eclipse;

import org.eclipse.jface.text.IDocument;
import org.eclipse.jface.text.ITextViewer;
import org.eclipse.jface.text.source.ISourceViewerExtension5;
import org.eclipse.lsp4e.LSPEclipseUtils;
import org.eclipse.lsp4e.LanguageServerWrapper;
import org.eclipse.lsp4e.LanguageServers;
import org.eclipse.lsp4e.LanguageServersRegistry;
import org.eclipse.lsp4e.LanguageServiceAccessor;
import org.eclipse.lsp4j.CodeLens;
import org.eclipse.lsp4j.CodeLensParams;
import org.eclipse.lsp4j.Command;
import org.eclipse.lsp4j.DidChangeWatchedFilesParams;
import org.eclipse.lsp4j.ExecuteCommandParams;
import org.eclipse.lsp4j.FileEvent;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.ui.IURIEditorInput;
import org.eclipse.ui.texteditor.ITextEditor;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/** The one server of the workspace, as LSP4E holds it. */
final class Server {

    private static final String ID = "org.sqlcj.eclipse.server";

    /** The start that was asked for last, guarded by this class. */
    private static CompletableFuture<LanguageServerWrapper> started = CompletableFuture.completedFuture(null);

    private Server() {
    }

    /** The links of a generated repository. LSP4E does not ask for them. */
    static CompletableFuture<List<? extends CodeLens>> links(String uri) {
        CodeLensParams params = new CodeLensParams(new TextDocumentIdentifier(uri));

        return started().thenCompose(
            wrapper -> wrapper.execute(server -> server.getTextDocumentService().codeLens(params))
        );
    }

    /** Runs the command of a link. */
    static void execute(Command command) {
        ExecuteCommandParams params = new ExecuteCommandParams(command.getCommand(), command.getArguments());

        started().thenCompose(
            wrapper -> wrapper.execute(server -> server.getWorkspaceService().executeCommand(params))
        );
    }

    /**
     * The server once it runs. LSP4E 0.19.7 can start a second process when it
     * is asked again during a start, and an editor asks for its links several
     * times while it opens. So every call waits for the start of the former one.
     */
    private static synchronized CompletableFuture<LanguageServerWrapper> started() {
        started = started.handle((wrapper, failure) -> LanguageServersRegistry.getInstance().getDefinition(ID))
            .thenApply(LanguageServiceAccessor::startLanguageServer)
            .thenCompose(wrapper -> wrapper.getServerCapabilitiesAsync().thenApply(capabilities -> wrapper));

        return started;
    }

    /** What LSP4E knows of the server, which may have stopped. */
    private static Optional<LanguageServerWrapper> known() {
        return LanguageServiceAccessor.getStartedWrappers(null, false)
            .stream()
            .filter(wrapper -> wrapper.serverDefinition.id.equals(ID))
            .findFirst();
    }

    /**
     * Tells a running server which files changed on disk. LSP4E does so only for
     * the project of the first file that needed the server.
     */
    static void filesChanged(List<FileEvent> events) {
        CompletableFuture.runAsync(
            () -> known().filter(LanguageServerWrapper::isActive)
                .ifPresent(
                    wrapper -> wrapper.sendNotification(
                        server -> server.getWorkspaceService()
                            .didChangeWatchedFiles(new DidChangeWatchedFilesParams(events))
                    )
                )
        );
    }

    /** Starts the server with the current settings if an open editor needs it. */
    static void restart() {
        SqlcjServer.forgetFailure();
        known().ifPresent(LanguageServerWrapper::stop);
        connectEditors();
    }

    /** Connects the open editors that LSP4E has not connected. */
    static void connectEditors() {
        // Without a configuration, no file was sqlcj's until now.
        OpenFiles.update();
        Editors.forEach(Server::connect);
    }

    private static void connect(ITextEditor editor) {
        if (!(editor.getEditorInput() instanceof IURIEditorInput file)) {
            return;
        }

        IDocument document = Editors.document(editor);

        // LSP4E has no URI for the document of an editor that it cannot connect.
        if (SqlcjFiles.isSent(file.getURI()) && LSPEclipseUtils.toUri(document) != null) {
            started().thenAccept(
                wrapper -> LanguageServers.forDocument(document)
                    .collectAll(server -> CompletableFuture.completedFuture(null))
            );
        } else if (SqlcjFiles.isGeneratedRepository(file.getURI())
            && editor.getAdapter(ITextViewer.class) instanceof ISourceViewerExtension5 viewer) {
            viewer.updateCodeMinings();
        }
    }
}
