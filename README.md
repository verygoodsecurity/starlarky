<p align="center"><a href="https://www.verygoodsecurity.com/"><img src="https://avatars.githubusercontent.com/u/17788525" width="256" alt="VGS Logo"></a></p>
<p align="center"><b><i>Starlarky</i></b><br/>VGS edition of Google's safe and hermetically sealed Starlark language</p>
<p align="center">
<a href="https://circleci.com/gh/verygoodsecurity/starlarky/tree/master"><img src="https://circleci.com/gh/verygoodsecurity/starlarky/tree/master.svg?style=svg" alt="circleci-test"></a>
<a href="https://github.com/verygoodsecurity/starlarky/releases"><img src="https://img.shields.io/github/v/release/verygoodsecurity/starlarky"/></a>
<a href="https://pypi.org/project/pylarky/"><img src="https://img.shields.io/pypi/v/pylarky"/></a>
<a href="https://github.com/verygoodsecurity/starlarky/blob/master/LICENSE"><img src="https://img.shields.io/github/license/verygoodsecurity/starlarky"/></a>


<!-- toc -->
* [Description](#description)
* [Project overview](#project-overview)
    * [Libstarlark](#libstarlark)
    * [Larky](#larky)
    * [Runlarky](#runlarky)
        * [Larky REPL](#larky-repl)
    * [Pylarky](#pylarky)
* [Examples](#examples)
    * [Rejecting requests without a valid signed token](#rejecting-requests-without-a-valid-signed-token)
    * [Shipping a host-owned module next to a script](#shipping-a-host-owned-module-next-to-a-script)
* [Developer setup](#developer-setup)
* [Depoyment process](#deployment-process)
<!-- tocstop -->

## Description
Starlarky is VGS in-house edition of [Bazel](https://bazel.build/)'s hermetically-sealed language created by Google called [Starlark](https://github.com/bazelbuild/starlark).
This language is used to run "unsafe" user-submitted code without exposing service at whole to possible attack and/or vulnerabilities.
Starlark has Python-like syntax and is created to support same structure of additional libraries. 
Key differences between Starlark and Python can be found [here](https://docs.bazel.build/versions/master/skylark/language.html#differences-with-python)


## Project overview

Starlarky is presented as a monorepo with different modules

### Libstarlark

_Libstarlark_ is a maven module, that contains Starlark compiler from [bazelbuild](https://github.com/bazelbuild/bazel/tree/master/src/main/java/net/starlark/java)
This module is being periodically updated from bazelbuild via this [script](https://github.com/verygoodsecurity/starlarky/blob/master/bin/update-starlark.py)
to maintain relevancy.

See more at Libstarlarky [README](https://github.com/verygoodsecurity/starlarky/blob/master/libstarlark/README.md)

To build run this command:
```bash
mvn versions:set -DnewVersion=<your-version> -pl libstarlark (optional)
mvn clean package -pl libstarlark
```

### Larky

_Larky_ is a maven module, that contains VGS additions to Starlark language.
Some additions ispired and taken from [Copybara](https://github.com/google/copybara/)

Here are some of them:
- JSR223 script engine
- Annotations to define additional libraries
- Extension [modules](https://github.com/verygoodsecurity/starlarky/blob/master/larky/src/main/java/com/verygood/security/larky/modules/README.md)

When upgrading Larky, update Java imports of `LarkyEvaluator` and
`DefaultLarkyInterpreter` to `com.verygood.security.larky.runtime`.
The interpreter constructor can throw `EvalException` if binding conversion fails.
Use `ParsedStarFile.interop()` to read, format, or call Starlark values from Java
after evaluation. It returns a `StarlarkInterop`.

To include source locations in `print()` output, create the engine with
`LarkyScriptEngine.builder().verbose(true).build()`. Output goes to the script
context's writer.

To build run this command:
```bash
mvn versions:set -DnewVersion=<your-version> -pl larky (optional)
mvn versions:set-property -Dproperty=libstarlark.version -DnewVersion=<larky-version> -pl larky
mvn clean package -pl larky
```

### Runlarky

_Runlarky_ is an example Larky invocation application.
It is a picocli command-line application, built as a GraalVM native executable, that runs Larky with input parameters.

To build run this command:
```bash
mvn versions:set -DnewVersion=<your-version> -pl runlarky (optional)
mvn versions:set-property -Dproperty=starlarky.version -DnewVersion=<larky-version> -pl runlarky
mvn clean package -pl runlarky -Pnative
```

This would build `larky-runner` executable in `runlarky/target` directory, that can be run from terminal

#### Invoke a vault function from a script

Give `larky-runner` the Vault API OAuth HTTPS origin and a file containing a short-lived,
vault-bound service-account token with `function-invocations:write`. The runner reads the token
at startup and adds a `functions` binding for that script run.

```bash
larky-runner --script invoke.star --output invocation.out \
  --functions-origin "$VAULT_OAUTH_ORIGIN" --functions-token-file "$VAULT_OAUTH_TOKEN_FILE"
```

```python
response = functions.invoke("FN4vM8r7Kq3sR9xY2bL6pD5n", b'{"message":"hello"}',
                            content_type="application/json")
print(response["status_code"], response["outcome"], response["invocation_id"])
```

The result contains `status_code`, `headers`, `body` as bytes, `invocation_id`, and `outcome`.
The runner sends one POST and does not follow redirects. When no response is received,
`status_code` is `None` and `outcome` is `unknown`. If an invocation ID was received, use
`GET /v1/function-invocations/{id}` with `function-invocations:read` to check its status.

#### Larky REPL

Run `larky-runner` with no arguments to get an interactive Larky prompt. It has the same environment as a script run by the runner, so Python builtins and `load()` of `@stdlib`, `@vendor` and `@vgs` modules work. Use it to try out a snippet or poke at a module before putting it in a script.

**Install a prebuilt binary.** Each release attaches native binaries to its [releases page](https://github.com/verygoodsecurity/starlarky/releases):

| Platform | Asset |
|---|---|
| Linux x86-64 | `larky-<version>-linux` (every release from 1.0.0 on) |
| Linux aarch64 | `larky-<version>-linux-aarch64` |
| macOS (Apple Silicon) | `larky-<version>-macos-aarch64` |
| Windows x64 | `larky-<version>-windows-x64.exe` |

The Linux aarch64, macOS and Windows binaries are built from the first release after 1.1.0 on. There is no Intel macOS or ARM Windows build, because GraalVM doesn't publish one.

```bash
chmod +x larky-1.1.1-linux
./larky-1.1.1-linux
```

The Linux binaries are dynamically linked against glibc (2.34 or newer) and zlib, so they run on Ubuntu 22.04+, Debian 12+ or RHEL 9+, but not on musl systems such as Alpine, nor in an empty (`scratch`) container image. In a container, use a glibc base image such as `debian:bookworm-slim` or `ubuntu:24.04`, or the published image below.

**Or run the container image.** Release tags (such as `v1.2.3`) publish `ghcr.io/verygoodsecurity/larky:<version>` and `latest`, for linux/amd64 and linux/arm64. It runs the binary as `nobody` on `debian:bookworm-slim`:

```bash
docker run --rm -i ghcr.io/verygoodsecurity/larky:latest -s /dev/stdin -o /dev/stdout < script.star
```

The macOS binary isn't signed. If macOS refuses to open a downloaded copy, remove the quarantine flag with `xattr -d com.apple.quarantine larky-<version>-macos-aarch64`.

**Build a native binary on macOS (Apple Silicon).** `install_graalvm.sh` downloads GraalVM into `.graalvm`, and the `native` profile builds `runlarky/target/larky-runner` with it. The native build takes several minutes.

```bash
./install_graalvm.sh
JAVA_HOME="$PWD/.graalvm/Contents/Home" mvn -B -q -pl runlarky -am -Pnative -DskipTests package
runlarky/target/larky-runner
```

**Or run it on the JVM, on any OS with Java 21.** This skips the native build:

```bash
mvn -B -q -pl runlarky -am -DskipTests package dependency:build-classpath -Dmdep.outputFile=target/classpath.txt
java -cp "runlarky/target/runlarky-1.0.0-SNAPSHOT.jar:$(cat runlarky/target/classpath.txt)" \
  com.verygood.security.run.LarkyEntrypoint
```

Both print three SLF4J warnings when they start; they're harmless. If Maven can't download a dependency, set up GitHub Packages access first (see [Developer setup](#developer-setup)).

**Use it:**

```
Larky interactive interpreter. Type :help for help, :quit or Ctrl-D to exit.
>>> load("@stdlib//base64", "base64")
>>> base64.b64encode(b"hi")
b"aGk="
>>> def add(a, b):
...     return a + b
...
>>> add(2, 3)
5
```

- The value of an expression is printed. A block (`def`, `if`, `for`) ends at a blank line.
- Tab completes names, attributes (`base64.<Tab>`) and `load()` labels. Up and down arrows walk through history, which is kept in `~/.larky_history`.
- Ctrl-C cancels the line you're typing, or stops a running evaluation, without leaving the REPL.
- Commands: `:help`, `:load <file>` (run a `.star` file in the session), `:reset` (forget every binding), `:quit` or Ctrl-D.
- Input can also be piped in. There's no prompt then, and the exit status is 1 if any input failed: `echo 'print(1 + 1)' | larky-runner` prints `2`.

Script mode (`-s`, `-i`, `-o`, `-l`, `-d`) works as before. `-s` and `-o` take file paths, so a script can come in on standard input and its result go to standard output:

```bash
./larky-1.1.1-linux -s /dev/stdin -o /dev/stdout < script.star
```

The result of the script's last expression is printed. A failing script exits with status 1 and prints its traceback on standard error.

### Pylarky

_Pylarky_ is pip lib-wrapper for runlarky to make larky calls conveniently from Python.

### Building and Running Tests

```bash
docker-compose build
docker compose run --rm maven /bin/sh -c "./install_graalvm.sh && ./build-and-test-java.sh"
docker compose run --rm python /bin/sh -c "./build-and-test-python.sh"
```

### Run individual larky stdlib test

```bash
mvn -Dtest='StdLibTest*' -Dlarky.stdlib_test=test_bytes.star org.apache.maven.plugins:maven-surefire-plugin:3.0.0-M5:test -pl larky
```

## Examples

Example scripts live next to their tests in
[`larky/src/test/resources/vgs_tests/examples`](larky/src/test/resources/vgs_tests/examples).
`VGSLibTests` runs every `test_default_*.star` there:

```bash
mvn test -pl larky -am -Dtest=VGSLibTests -Dlarky.vgs_test=test_default_request_validation.star -Dsurefire.failIfNoSpecifiedTests=false
```

### Preserving repeated HTTP response headers

```python
load("@vgs//http/request", "VGSHttpRequest")
load("@vgs//http/response", "VGSHttpResponse")
```

The `VGSHttpResponse` constructor and `response.headers` assignment accept a
dict or a sequence of `(name, value)` pairs. `response.headers.items()` returns
every header line in insertion order, with its original name spelling.

- `response.headers[name]` reads the first value, ignoring case.
- `response.get_all_headers(name)` returns every value in order.
- `response.add_header(name, value)` and `response.headers[name] = value` replace
  all values for the name.
- `response.append_header(name, value)` adds a line at the end.
- `response.remove_header(name)` removes every value for the name.

The host can materialize the ordered pairs inside the script and serialize them
as separate header lines.

### Rejecting requests without a valid signed token

[`request_validation.star`](larky/src/test/resources/vgs_tests/examples/request_validation.star)
reads `Authorization: Bearer <JWT>`, verifies the token with the issuer's public key (kept in
the vault and revealed by alias), checks `exp`, `nbf`, `aud` and `iss` with
`load("@vendor//jose", "jwt")`, and answers `401` with
`proxy.ShortCircuitResponse(VGSHttpResponse(status_code=401, ...))` when any check fails.

- **Algorithms.** `jwt.decode` verifies JWS signatures made with HS256, HS384, HS512 (HMAC),
  RS256, RS384, RS512 (RSA PKCS#1 v1.5) and ES256, ES384, ES512 (ECDSA), as listed in
  `vendor/jose/constants/algorithms.star`. `none` is never accepted, and a PEM public key is
  refused as an HMAC secret. Pass only the algorithms your issuer uses in `algorithms=`.
- **Time.** Scripts cannot read the clock, so `jwt.decode` requires `now=` (seconds since the
  epoch) and fails without it. The time has to
  come from the host. Larky does not provide it and does not define what the `ctx` argument of
  `process(input, ctx)` contains; the example assumes the proxy sets a request header with the
  time it received the request and drops any copy sent by the client.
- **Proxy behaviour.** Larky only returns the `ShortCircuitResponse`. Whether the upstream is
  skipped, whether aliases in the request are revealed or deleted, and whether the request is
  billed are decided by the proxy that runs the script.

### Configuring a Starlark evaluation

JSR-223 hosts supply per-run limits and module providers through
`LarkyScriptContext.setSettings(EvaluationSettings)`. Import `EvaluationSettings` and
`EvaluationMetadata` from `com.verygood.security.larky.runtime`. Migrate any
`LARKY_EVAL_*` bindings before adopting this version. Use
`LarkyScriptContext.metadata()` for the evaluation outcome and step counts, with library
initialization steps reported separately. Custom JSR-223 contexts can implement
`SupportsMetadata` to receive compiled evaluation metadata. Hosts using `LarkyScript`
directly can pass the settings to the evaluation overload.

### Calling a compiled script within one evaluation

Java hosts can build Starlark inputs, call script functions, and inspect or update their
results with `LarkyScriptEvaluator`. Pass the compiled script and the context for this run.
The standard console streams are wrapped only when a caller asks for them.

```java
var context = LarkyScriptContext.builder()
    .settings(settings)
    .writer(logWriter)
    .build();
Object result = LarkyScriptEvaluator.compute(
    compiled, context, input, (run, value) -> run.call("process", value));
```

The callback runs synchronously after the script's top level, on the same Starlark thread
and with the same limits and log writer. It can call other functions and mutate values
owned by this evaluation until it returns. Those values freeze when the scope closes,
including on failure. Loaded library globals are already frozen. The result goes back
to Java and the evaluation metadata is available on `context`.

### Shipping a host-owned module next to a script

A host that runs a customer's script through the JSR223 engine can pass other files with it in
the `LarkyScriptEngine.MODULES` engine property (a `Map<String, String>` of file name to
source); the script loads them by name, e.g. `load("vgs_owned", "sign")` for `vgs_owned.star`.
Each loads into its own module. `LarkyScriptEngine.CACHE_NAMESPACE` (e.g. a tenant ID) keeps
the compiled programs of these files apart per namespace in Larky's cache.

[`OpaqueModuleExampleTest`](larky/src/test/java/com/verygood/security/larky/jsr223/OpaqueModuleExampleTest.java)
ships a module that keeps a vault alias in `_KEY_ALIAS` and exposes `sign(message)`, which
reveals the key behind the alias and returns an HMAC. Names that start with `_` are private to
their file, so `load("vgs_owned", "_KEY_ALIAS")` fails when the script is compiled with
`symbol '_KEY_ALIAS' is private and cannot be imported`.

```bash
mvn test -pl larky -am -Dtest=OpaqueModuleExampleTest -Dsurefire.failIfNoSpecifiedTests=false
```

What this hides, and what it does not:

- The value stays hidden only while no public function returns it, returns something derived
  from it that gives it away, or puts it in an error message. A private name is not access
  control.
- The script can call the public functions with any arguments, as often as it likes: the module
  is an oracle for whatever they do (here, an HMAC of any message the script chooses).
- The script can call `vault.reveal` itself on any alias it learns some other way.
- Storing a module per tenant, choosing which modules to pass with which script, and keeping
  tenants apart are up to the host (e.g. the proxy). Larky only loads the files it is given.

## Developer setup

Building Starlarky requires JDK 21 or newer and Maven 3.9 or newer; a build of the whole project
stops at the start with a message saying so if either is older. With those installed, build and
install all modules from the repository root with:
```bash
mvn clean install
```

Maven must also be configured to retrieve artifacts from Github.
1) Generate an access token using [Github's instructions](https://docs.github.com/en/github/authenticating-to-github/creating-a-personal-access-token).  The token needs `read:packages` scopes.
2) You must enable SSO for verygoodsecurity

3) Place the token in your `~/.m2/settings.xml` file.  For example (look for `github-username` and `github-api-key` to be replaced with your values):
```
<?xml version='1.0' encoding='us-ascii'?>
<settings xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:schemaLocation="http://maven.apache.org/SETTINGS/1.0.0                           https://maven.apache.org/xsd/settings-1.0.0.xsd">
      <localRepository />
      <interactiveMode />
      <usePluginRegistry />
      <offline />
      <pluginGroups />
      <servers>
          <server>
              <id>github</id>
              <username>github-username</username>
              <password>github-api-key</password>
          </server>
      </servers>
      <mirrors />
      <proxies />
      <profiles />
      <activeProfiles />
    </settings>
```

## Deployment process
Release-please plugin manages creation of tag&release.
