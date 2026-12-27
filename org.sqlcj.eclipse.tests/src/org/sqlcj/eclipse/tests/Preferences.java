package org.sqlcj.eclipse.tests;

import org.eclipse.jface.preference.PreferenceDialog;
import org.eclipse.jface.preference.PreferencePage;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Text;
import org.eclipse.ui.dialogs.PreferencesUtil;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The page of the plugin in the open dialog of the preferences. */
final class Preferences implements AutoCloseable {

    private final PreferenceDialog dialog;

    private Preferences(PreferenceDialog dialog) {
        this.dialog = dialog;
    }

    static Preferences open() throws Exception {
        return Ide.onUiThread(() -> {
            PreferenceDialog dialog = PreferencesUtil.createPreferenceDialogOn(
                Ide.page().getWorkbenchWindow().getShell(),
                "org.sqlcj.eclipse.settings",
                null,
                null
            );

            dialog.setBlockOnOpen(false);
            dialog.open();
            assertEquals("sqlcj", ((PreferencePage) dialog.getSelectedPage()).getTitle());

            return new Preferences(dialog);
        });
    }

    void setJdk(String value) throws Exception {
        setText(0, value);
    }

    void setServerJar(String value) throws Exception {
        setText(1, value);
    }

    private void setText(int index, String value) throws Exception {
        Ide.onUiThread(() -> {
            all(Text.class).stream().filter(text -> (text.getStyle() & SWT.READ_ONLY) == 0).toList().get(index)
                .setText(value);

            return null;
        });
    }

    /** Presses Apply. */
    void apply() throws Exception {
        Ide.onUiThread(() -> {
            all(Button.class).stream()
                .filter(button -> button.getText().replace("&", "").equals("Apply"))
                .findFirst()
                .orElseThrow()
                .notifyListeners(SWT.Selection, null);

            return null;
        });
    }

    private <T extends Control> List<T> all(Class<T> type) {
        List<T> found = new ArrayList<>();

        collect(((PreferencePage) dialog.getSelectedPage()).getControl().getParent().getParent(), type, found);

        return found;
    }

    private static <T extends Control> void collect(Control control, Class<T> type, List<T> found) {
        if (type.isInstance(control)) {
            found.add(type.cast(control));
        }

        if (control instanceof Composite composite) {
            for (Control child : composite.getChildren()) {
                collect(child, type, found);
            }
        }
    }

    @Override
    public void close() throws Exception {
        Ide.onUiThread(dialog::close);
    }
}
