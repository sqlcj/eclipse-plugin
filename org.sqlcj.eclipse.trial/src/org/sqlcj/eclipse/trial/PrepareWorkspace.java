package org.sqlcj.eclipse.trial;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IProjectDescription;
import org.eclipse.core.resources.IWorkspace;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.IPath;
import org.eclipse.core.runtime.preferences.IEclipsePreferences;
import org.eclipse.core.runtime.preferences.InstanceScope;
import org.eclipse.equinox.app.IApplication;
import org.eclipse.equinox.app.IApplicationContext;

import java.nio.file.Path;

/** Imports the project in the directory that the only argument names, and leaves out the welcome page. */
public final class PrepareWorkspace implements IApplication {

    @Override
    public Object start(IApplicationContext context) throws Exception {
        String[] arguments = (String[]) context.getArguments().get(IApplicationContext.APPLICATION_ARGS);
        Path directory = Path.of(arguments[0]);
        IWorkspace workspace = ResourcesPlugin.getWorkspace();
        IProjectDescription description = workspace.loadProjectDescription(
            IPath.fromPath(directory.resolve(".project"))
        );
        IProject project = workspace.getRoot().getProject(description.getName());

        project.create(description, null);
        project.open(null);

        IEclipsePreferences preferences = InstanceScope.INSTANCE.getNode("org.eclipse.ui");

        preferences.putBoolean("showIntro", false);
        preferences.put("defaultPerspectiveId", "org.eclipse.jdt.ui.JavaPerspective");
        preferences.flush();
        workspace.save(true, null);

        return IApplication.EXIT_OK;
    }

    @Override
    public void stop() {
        // The import is short.
    }
}
