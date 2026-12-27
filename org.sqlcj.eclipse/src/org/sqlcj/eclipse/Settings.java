package org.sqlcj.eclipse;

import org.eclipse.core.runtime.preferences.ConfigurationScope;
import org.eclipse.core.runtime.preferences.IEclipsePreferences;

/**
 * The settings, which belong to the installation of Eclipse. No project and no
 * workspace can have them, because they decide which program runs.
 *
 * @param jdk the home directory of the JDK that runs the server, or an empty
 *     text for the Java that Eclipse runs on
 * @param serverJar the JAR of the server, or an empty text for the one in the
 *     plugin
 */
record Settings(String jdk, String serverJar) {

    static final String JDK = "jdk";
    static final String SERVER_JAR = "serverJar";

    static Settings read() {
        IEclipsePreferences preferences = ConfigurationScope.INSTANCE.getNode(Activator.PLUGIN_ID);

        return new Settings(preferences.get(JDK, ""), preferences.get(SERVER_JAR, ""));
    }
}
