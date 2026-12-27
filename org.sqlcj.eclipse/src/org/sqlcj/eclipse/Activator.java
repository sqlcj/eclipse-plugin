package org.sqlcj.eclipse;

import org.eclipse.core.resources.IResourceChangeEvent;
import org.eclipse.core.resources.ResourcesPlugin;
import org.osgi.framework.BundleActivator;
import org.osgi.framework.BundleContext;

/** Listens to the workspace and its editors from the first file on that could belong to sqlcj. */
public final class Activator implements BundleActivator {

    static final String PLUGIN_ID = "org.sqlcj.eclipse";

    private final WorkspaceListener listener = new WorkspaceListener();

    @Override
    public void start(BundleContext context) {
        ResourcesPlugin.getWorkspace().addResourceChangeListener(listener, IResourceChangeEvent.POST_CHANGE);
        OpenFiles.watch();
    }

    @Override
    public void stop(BundleContext context) {
        ResourcesPlugin.getWorkspace().removeResourceChangeListener(listener);
    }
}
