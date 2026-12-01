package com.verygood.security.run;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import picocli.CommandLine;

/** {@code larky-runner --steps} reports the steps a host reads, so a script can be measured locally. */
public class LarkyEntrypointStepsTest {

  @Rule public TemporaryFolder tmp = new TemporaryFolder();

  private static final Pattern LINE =
      Pattern.compile(
          "larky: outcome=(\\w+) steps=(\\d+) library_init_steps=(\\d+) engine=(\\S+) elapsed_ms=\\d+");

  private static Matcher run(Path dir, String script, String... options) throws Exception {
    Path file = dir.resolve("script.star");
    Files.writeString(file, script);
    String[] args = new String[options.length + 6];
    args[0] = "-s";
    args[1] = file.toString();
    args[2] = "-o";
    args[3] = dir.resolve("out.txt").toString();
    args[4] = "-l";
    args[5] = dir.resolve("log.txt").toString();
    System.arraycopy(options, 0, args, 6, options.length);

    StringWriter captured = new StringWriter();
    CommandLine cmd = new CommandLine(new LarkyEntrypoint());
    cmd.setErr(new PrintWriter(captured, true));
    cmd.execute(args);
    Matcher m = LINE.matcher(captured.toString());
    assertTrue("no steps line in: " + captured, m.find());
    return m;
  }

  @Test
  public void stepsAreReportedAndTheSameOnEveryRun() throws Exception {
    Path dir = tmp.getRoot().toPath();
    String script = "def f():\n    return [i * i for i in range(50)]\noutput = f()\n";

    Matcher first = run(dir, script, "--steps");
    Matcher second = run(dir, script, "--steps");

    assertEquals("OK", first.group(1));
    assertEquals("tree-walker", first.group(4));
    assertNotEquals("0", first.group(2));
    assertEquals(first.group(2), second.group(2));
  }

  @Test
  public void aStepLimitStopsTheRunAndIsReported() throws Exception {
    Path dir = tmp.getRoot().toPath();
    Matcher m =
        run(
            dir,
            "def f():\n    t = 0\n    for i in range(100000):\n        t += i\n    return t\noutput = f()\n",
            "--steps",
            "--step-limit",
            "1000");

    assertEquals("STEP_LIMIT", m.group(1));
  }

  @Test
  public void aStepLimitThatIsNotPositiveIsAUsageError() throws Exception {
    Path file = tmp.getRoot().toPath().resolve("script.star");
    Files.writeString(file, "output = 1\n");
    for (String limit : new String[] {"0", "-10"}) {
      StringWriter captured = new StringWriter();
      CommandLine cmd = new CommandLine(new LarkyEntrypoint());
      cmd.setErr(new PrintWriter(captured, true));

      int exit = cmd.execute("-s", file.toString(), "--step-limit", limit);

      assertEquals(CommandLine.ExitCode.USAGE, exit);
      assertTrue(captured.toString(), captured.toString().contains("--step-limit must be positive"));
    }
  }

  @Test
  public void aResultThatCannotBeRenderedIsNotReportedAsOk() throws Exception {
    Path dir = tmp.getRoot().toPath();
    Path file = dir.resolve("script.star");
    Files.writeString(
        file,
        "load('@stdlib//larky', 'larky')\n"
            + "def _repr():\n"
            + "    fail('cannot render')\n"
            + "R = larky.struct(__repr__ = _repr)\n"
            + "[R]\n");
    StringWriter captured = new StringWriter();
    CommandLine cmd = new CommandLine(new LarkyEntrypoint());
    cmd.setErr(new PrintWriter(captured, true));

    int exit =
        cmd.execute(
            "-s", file.toString(),
            "-o", dir.resolve("out.txt").toString(),
            "-l", dir.resolve("log.txt").toString(),
            "--steps");

    assertNotEquals(CommandLine.ExitCode.OK, exit);
    Matcher m = LINE.matcher(captured.toString());
    assertTrue("no steps line in: " + captured, m.find());
    assertEquals(captured.toString(), "SCRIPT_ERROR", m.group(1));
    assertFalse(captured.toString(), m.find());
  }
}
