package org.sqlcj.eclipse;

import org.eclipse.core.expressions.PropertyTester;
import org.eclipse.ui.IURIEditorInput;

import java.net.URI;

/** Answers the conditions in plugin.xml. */
public final class FileTester extends PropertyTester {

    @Override
    public boolean test(Object receiver, String property, Object[] arguments, Object expected) {
        return switch (property) {
            // Without this, LSP4E logs an error for each request to a server that cannot run.
            case "isSent" -> !SqlcjServer.hasFailed() && SqlcjFiles.isSent((URI) receiver);
            case "isGeneratedRepository" -> SqlcjFiles.isGeneratedRepository(((IURIEditorInput) receiver).getURI());
            default -> false;
        };
    }
}
