package org.sqlcj.eclipse;

import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.jface.text.BadLocationException;
import org.eclipse.jface.text.IDocument;
import org.eclipse.jface.text.ITextViewer;
import org.eclipse.jface.text.codemining.AbstractCodeMiningProvider;
import org.eclipse.jface.text.codemining.ICodeMining;
import org.eclipse.jface.text.codemining.LineHeaderCodeMining;
import org.eclipse.lsp4j.CodeLens;
import org.eclipse.ui.IURIEditorInput;
import org.eclipse.ui.texteditor.ITextEditor;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** The server's links in the Java editor of a generated repository. */
public final class LinkProvider extends AbstractCodeMiningProvider {

    @Override
    public CompletableFuture<List<? extends ICodeMining>> provideCodeMinings(
        ITextViewer viewer,
        IProgressMonitor monitor
    ) {
        IDocument document = viewer.getDocument();
        IURIEditorInput repository = (IURIEditorInput) getAdapter(ITextEditor.class).getEditorInput();

        // Eclipse's own URI starts with file:/ and not with file:///.
        return Server.links(Path.of(repository.getURI()).toUri().toString())
            // LSP4E has shown why there is no server.
            .handle((links, failure) -> failure == null ? codeMinings(links, document) : List.of());
    }

    private List<ICodeMining> codeMinings(List<? extends CodeLens> links, IDocument document) {
        List<ICodeMining> codeMinings = new ArrayList<>();

        for (CodeLens link : links) {
            try {
                codeMinings.add(new Link(link, document));
            } catch (BadLocationException e) {
                // The text in the editor is shorter than the file.
            }
        }

        return codeMinings;
    }

    private final class Link extends LineHeaderCodeMining {

        private Link(CodeLens link, IDocument document) throws BadLocationException {
            super(
                link.getRange().getStart().getLine(),
                document,
                LinkProvider.this,
                click -> Server.execute(link.getCommand())
            );
            setLabel(link.getCommand().getTitle());
        }
    }
}
