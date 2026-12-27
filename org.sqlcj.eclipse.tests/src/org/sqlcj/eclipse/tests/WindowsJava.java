package org.sqlcj.eclipse.tests;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Creates a java.exe that writes a line for each start. Windows runs no script
 * under this name, but every Windows has a compiler for C#.
 */
final class WindowsJava {

    /**
     * The other Java is a process of its own. Both are in one job, which ends the
     * other one when this one is killed.
     */
    private static final String SOURCE = """
        using System;
        using System.Diagnostics;
        using System.IO;
        using System.Runtime.InteropServices;
        using System.Threading;

        class Java {

            [DllImport("kernel32.dll", CharSet = CharSet.Unicode)]
            static extern IntPtr CreateJobObject(IntPtr attributes, string name);

            [DllImport("kernel32.dll")]
            static extern bool SetInformationJobObject(IntPtr job, int type, byte[] limits, int length);

            [DllImport("kernel32.dll")]
            static extern bool AssignProcessToJobObject(IntPtr job, IntPtr process);

            static int Main() {
                string java = @"%s";

                // Another start can write at the same time, which Windows refuses.
                for (int i = 0; i < 100; i++) {
                    try {
                        File.AppendAllText(@"%s", "started\\n");
                        break;
                    } catch (IOException) {
                        Thread.Sleep(10);
                    }
                }

                if (java == "") {
                    return 0;
                }

                // JOBOBJECT_EXTENDED_LIMIT_INFORMATION with JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE
                byte[] limits = new byte[144];
                IntPtr job = CreateJobObject(IntPtr.Zero, null);

                BitConverter.GetBytes(0x2000).CopyTo(limits, 16);

                if (!SetInformationJobObject(job, 9, limits, limits.Length)
                    || !AssignProcessToJobObject(job, Process.GetCurrentProcess().Handle)) {
                    return 1;
                }

                string line = Environment.CommandLine;
                int end = line[0] == '"' ? line.IndexOf('"', 1) + 1 : line.IndexOf(' ');
                ProcessStartInfo start = new ProcessStartInfo(java, line.Substring(end));

                // The other Java then has the streams of this one.
                start.UseShellExecute = false;

                using (Process process = Process.Start(start)) {
                    process.WaitForExit();

                    return process.ExitCode;
                }
            }
        }
        """;

    private WindowsJava() {
    }

    /** @param java the Java that then runs, or null */
    static Path create(Path home, Path record, Path java) throws Exception {
        Path bin = Files.createDirectories(home.resolve("bin"));
        Path source = Files.writeString(
            home.resolve("java.cs"),
            SOURCE.formatted(java == null ? "" : java, record)
        );
        Process compiler = new ProcessBuilder(
            System.getenv("SystemRoot") + "\\Microsoft.NET\\Framework64\\v4.0.30319\\csc.exe",
            "/nologo",
            "/platform:x64",
            "/out:" + bin.resolve("java.exe"),
            source.toString()
        ).inheritIO().start();

        assertEquals(0, compiler.waitFor());

        return home;
    }
}
