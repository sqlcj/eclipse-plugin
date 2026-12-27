package org.sqlcj.eclipse;

import org.eclipse.core.runtime.preferences.ConfigurationScope;
import org.eclipse.jface.preference.DirectoryFieldEditor;
import org.eclipse.jface.preference.FieldEditorPreferencePage;
import org.eclipse.jface.preference.FileFieldEditor;
import org.eclipse.ui.IWorkbench;
import org.eclipse.ui.IWorkbenchPreferencePage;
import org.eclipse.ui.preferences.ScopedPreferenceStore;

/** The page sqlcj of the preferences. */
public final class SettingsPage extends FieldEditorPreferencePage implements IWorkbenchPreferencePage {

    public SettingsPage() {
        super(GRID);
        setPreferenceStore(new ScopedPreferenceStore(ConfigurationScope.INSTANCE, Activator.PLUGIN_ID));
        setDescription(
            """
                Both can stay empty. The server then runs on the Java that Eclipse runs on.

                JDK: the home directory of a JDK 17 or later to use instead.
                Server JAR: a sqlcj language server to use instead of the one in the plugin.
                """
        );
    }

    @Override
    public void init(IWorkbench workbench) {
        // The page needs nothing of the workbench.
    }

    @Override
    protected void createFieldEditors() {
        addField(new DirectoryFieldEditor(Settings.JDK, "JDK:", getFieldEditorParent()));
        addField(new FileFieldEditor(Settings.SERVER_JAR, "Server JAR:", true, getFieldEditorParent()));
    }

    @Override
    public boolean performOk() {
        Settings former = Settings.read();
        boolean closes = super.performOk();

        if (!Settings.read().equals(former)) {
            Server.restart();
        }

        return closes;
    }
}
