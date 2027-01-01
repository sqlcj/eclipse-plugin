# Contributing

## Requirements

- Maven, running on a JDK 21.
- For the tests on Linux, `xvfb-run`.
- The JAR of the sqlcj language server. Build it in the
  [sqlcj](https://github.com/sqlcj/sqlcj) repository and copy it here. Git ignores
  it, and the build fails without it.

```bash
mkdir -p org.sqlcj.eclipse/server
cp ../sqlcj/sqlcj-language-server/target/sqlcj-language-server-*.jar org.sqlcj.eclipse/server/sqlcj-language-server.jar
```

## Building and testing

```bash
xvfb-run -a mvn clean verify
```

The first run downloads about 500 MB from the repository of Eclipse 2026-03, the
oldest supported release, to Maven's cache.

The installable plugin is
`org.sqlcj.eclipse.repository/target/sqlcj-eclipse-0.1.2.zip`.

The tests run the plugin and the real server in an Eclipse on a virtual screen.
That one has a home directory and a workspace of its own, so your own Eclipse is
not touched. On Linux, the build refuses any other screen. macOS and Windows have
no virtual screen, so there `mvn clean verify` opens the windows on yours. To run
one class, add `-Dtest=OutcomesTest`.

GitHub runs the tests on Linux, macOS, and Windows for every push to `master` and
every pull request.

`releases/` has the Eclipse releases to build and test with. The one of 2026-12
needs Maven on a JDK 25:

```bash
xvfb-run -a mvn clean verify -Declipse.release=2026-12
```

## Trying it

```bash
mvn clean verify -Dtrial
```

This works on Linux only. It builds the plugin without running the tests. Then it installs Eclipse 2026-03
and the plugin in `trial/target`, generates the code of a copy of the sample
project, and opens that. This Eclipse has a home directory and a workspace of its
own too. The installation accepts the licenses of the installed features without
asking. The command ends when you close Eclipse.

Open `db/users.sql`, and misspell `email` in the last line. Then press F3 on
`FindUserByEmail`, and click **Go to SQL Query** above the method that opens.
Eclipse shows other errors in the generated code, because the sample has no
sqlcj runtime.
