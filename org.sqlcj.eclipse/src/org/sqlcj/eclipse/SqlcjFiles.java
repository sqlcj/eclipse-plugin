package org.sqlcj.eclipse;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Tells which files belong to sqlcj, by their names and places. */
final class SqlcjFiles {

    private static final List<String> CONFIGURATIONS = List.of("sqlcj.yaml", "sqlcj.yml");

    private SqlcjFiles() {
    }

    static boolean isConfiguration(String name) {
        return CONFIGURATIONS.contains(name);
    }

    static boolean isSqlOrConfiguration(String name) {
        return name.endsWith(".sql") || isConfiguration(name);
    }

    /** Whether the server gets the file when it is open. */
    static boolean isSent(URI uri) {
        if (!isLocal(uri)) {
            return false;
        }

        Path file = Path.of(uri);

        return isSqlOrConfiguration(String.valueOf(file.getFileName())) && hasConfiguration(file);
    }

    private static boolean hasConfiguration(Path file) {
        for (Path directory = file.getParent(); directory != null; directory = directory.getParent()) {
            if (CONFIGURATIONS.stream().map(directory::resolve).anyMatch(Files::isRegularFile)) {
                return true;
            }
        }

        return false;
    }

    /**
     * Whether sqlcj generated the repository, which its manifest beside the
     * directory tells. It keeps a repository written by hand out.
     */
    static boolean isGeneratedRepository(URI uri) {
        if (!isLocal(uri)) {
            return false;
        }

        Path file = Path.of(uri);
        Path directory = file.getParent();

        return String.valueOf(file.getFileName()).endsWith("Repository.java")
            && directory != null
            && directory.endsWith("repositories")
            && Files.isRegularFile(directory.resolveSibling("sqlcj-manifest.txt"));
    }

    private static boolean isLocal(URI uri) {
        return uri != null && "file".equals(uri.getScheme());
    }
}
