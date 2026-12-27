# sqlcj for Eclipse

[sqlcj](https://github.com/sqlcj/sqlcj) generates type-safe Java code from your
PostgreSQL queries. This plugin shows the errors sqlcj finds in your query and
schema files while you type, before you save:

```sql
-- name: FindUserByEmail :optional
SELECT *
FROM users
WHERE emial = :email;
```

Here `emial` is underlined, because `users` has no such column:

![The word emial is underlined, and sqlcj asks whether email was meant](images/errors.png)

New to sqlcj? The [quickstart](https://sqlcj.org/docs/latest/quickstart/) sets up
a first project.

## Between a query and its method

- **From SQL to Java:** press F3, or Ctrl+click, on the name `FindUserByEmail` in
  the line `-- name:`. It opens the generated repository at the method
  `findUserByEmail`.
- **From Java to SQL:** click **Go to SQL Query** above the method in the
  generated repository. It opens the query file with the name `FindUserByEmail`
  selected.

![The link Go to SQL Query above the generated method findUserByEmail](images/link.png)

Generate the code with sqlcj first, and again after you rename a query. The
plugin does not generate it. After generating outside Eclipse, refresh the
project (F5), because Eclipse opens only files it knows.

Your own Java code reaches the SQL through the generated method: go to the
method's declaration, and click the link there.

## Requirements

- Eclipse 2026-03 or later, with its Java tools for the link in the generated
  repository.
- A `sqlcj.yaml` or `sqlcj.yml`, in the directory of the SQL files or in one
  above.

You need no Java for the plugin. It uses the one Eclipse runs on.

## Installing

Choose **Help > Install New Software**, enter this address in **Work with**, and
press Enter:

```text
https://eclipse.sqlcj.org
```

Select **sqlcj** and follow the steps. Eclipse can ask whether you trust the
plugin, because it is not signed. Keep the update site of your Eclipse release
enabled, because Eclipse can need LSP4E from there.

**Help > Check for Updates** finds later versions. To install without the address,
download the ZIP of a [release](https://github.com/sqlcj/eclipse-plugin/releases),
and choose it with **Add** and **Archive**.

## Settings

Both settings are in **Window > Preferences > sqlcj**, and both can stay empty:

| Setting | Value |
| --- | --- |
| JDK | The home directory of a JDK 17 or later to use instead of the Java of Eclipse |
| Server JAR | A sqlcj language server to use instead of the one in the plugin |

A change restarts the server.

They belong to the Eclipse installation and not to a workspace or a project,
because they decide which program runs. Eclipse has no trusted projects, so the
plugin also reads the files of a project you do not trust. Nothing in a project or
a workspace can name another program or JAR. The installed JREs of the workspace,
`JAVA_HOME`, and `PATH` are not used.

## The editor for SQL files

The plugin works in the **Generic Code Editor**. Eclipse for Enterprise Java and
Web Developers opens SQL files in an editor of its Data Tools, where nothing is
underlined. The plugin therefore makes the Generic Code Editor the default for the
SQL files below a `sqlcj.yaml` or `sqlcj.yml`. Other SQL files stay as they are.

If you have opened a file with **Open With** before, Eclipse keeps that choice.
Use **Open With > Generic Code Editor** to change it.

## When something is missing

- **Nothing is underlined.** When the server cannot start, Eclipse shows one
  dialog with the reason. The plugin tries again after you change its settings
  or restart Eclipse. The server's errors are also in the file `.metadata/.log`
  of the workspace.
- **Nothing is underlined after you imported a project.** Close a file that was
  open before the import, and open it from the new project.
- **Nothing is underlined in a project that contains another one.** The errors
  belong to the innermost project of the workspace that has the file. Close the
  file wherever it is open, and then open it from the innermost project. If you
  imported that project while the file was open, restart Eclipse between the two
  steps.
- **F3 does not open the method.** Generate the code and refresh the project. If a
  JDK is set in the preferences, it must be one with the compiler. With a plain
  Java runtime, errors are still underlined, but F3 and the link are missing.
- **There is no link above the method.** Check **Enable code minings** in
  **Window > Preferences > Java > Editor > Code Minings**.

## License

[Apache License 2.0](LICENSE). [NOTICE](NOTICE) names the software in the
plugin.
