package com.verygood.security.larky.runtime;


import static com.google.common.truth.Truth.assertThat;
import static org.junit.Assert.assertThrows;

import com.google.common.collect.ImmutableMap;

import com.verygood.security.larky.console.testing.TestingConsole;
import com.verygood.security.larky.parser.InMemMapBackedStarFile;
import com.verygood.security.larky.parser.LarkyScript;
import com.verygood.security.larky.parser.StarFile;

import net.starlark.java.eval.Module;
import net.starlark.java.eval.Mutability;
import net.starlark.java.eval.Starlark;
import net.starlark.java.eval.StarlarkSemantics;
import net.starlark.java.eval.StarlarkThread;
import net.starlark.java.syntax.FileOptions;
import net.starlark.java.syntax.ParserInput;

import java.io.IOException;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class LarkyEvaluatorTest {

  @Before
  public void setUp() {
  }

  @After
  public void tearDown() {
  }

  @Test
  public void testErrorMessageOnFailedLoad() {
    StarlarkThread thread = StarlarkThread.createTransient(Mutability.create(), StarlarkSemantics.DEFAULT);
    LarkyEvaluator.LarkyLoader larkyLoader = new LarkyEvaluator.LarkyLoader(
      new InMemMapBackedStarFile(ImmutableMap.of(), "vendor/herp.star"),
      new LarkyEvaluator(
        new LarkyScript(LarkyScript.StarlarkMode.STRICT), new TestingConsole()));

     thread.setLoader(larkyLoader);
     Starlark.UncheckedEvalException ex =
         assertThrows(
             Starlark.UncheckedEvalException.class,
             () ->
                 Starlark.execFile(
                     ParserInput.fromString("load('@stdlib//does/not/exist', 'x')", "herp.star"),
                     FileOptions.DEFAULT,
                     Module.create(),
                   thread));
     assertThat(ex.getCause()).hasMessageThat()
       .contains("Unable to find resource: stdlib/does/not/exist.star and additionally " +
                   "there was no module for stdlib/does/not/exist/__init__.star found) " +
                   "while attempting to load @stdlib//does/not/exist from module: vendor/herp.star");
   }

  @Test
  public void testMissingLarkyModuleIsTheScriptsError() {
    LarkyEvaluator evaluator =
        new LarkyEvaluator(
            new LarkyScript(LarkyScript.StarlarkMode.STRICT), new TestingConsole());

    RuntimeException thrown =
        assertThrows(
            RuntimeException.class,
            () ->
                evaluator.eval(
                    InMemMapBackedStarFile.createStarFile(
                        "main.star", "load('@stdlib//does/not/exist', 'x')")));

    assertThat(thrown).hasMessageThat().contains("Unable to find resource: stdlib/does/not/exist.star");
    assertThat(evaluator.lastMetadata().outcome())
        .isEqualTo(EvaluationMetadata.Outcome.SCRIPT_ERROR);
  }

  @Test
  public void testTestOnlyModuleIsTheScriptsError() {
    LarkyEvaluator evaluator =
        new LarkyEvaluator(
            new LarkyScript(LarkyScript.StarlarkMode.STRICT), new TestingConsole());

    RuntimeException thrown =
        assertThrows(
            RuntimeException.class,
            () ->
                evaluator.eval(
                    InMemMapBackedStarFile.createStarFile(
                        "main.star", "load('@stdlib//unittest', 'unittest')")));

    assertThat(thrown).hasMessageThat().contains("is a test-only module");
    assertThat(evaluator.lastMetadata().outcome())
        .isEqualTo(EvaluationMetadata.Outcome.SCRIPT_ERROR);
  }

  @Test
  public void testReadFailureOfEntryFileReplacesPreviousOutcome() throws Exception {
    LarkyEvaluator evaluator =
        new LarkyEvaluator(
            new LarkyScript(LarkyScript.StarlarkMode.STRICT), new TestingConsole());
    evaluator.eval(InMemMapBackedStarFile.createStarFile("ok.star", "x = 1"));
    assertThat(evaluator.lastMetadata().outcome()).isEqualTo(EvaluationMetadata.Outcome.OK);

    IOException failure = new IOException("disk gone");
    StarFile unreadable =
        new StarFile() {
          @Override
          public StarFile resolve(String path) {
            throw new UnsupportedOperationException();
          }

          @Override
          public String path() {
            return "bad.star";
          }

          @Override
          public byte[] readContentBytes() throws IOException {
            throw failure;
          }

          @Override
          public String getIdentifier() {
            return path();
          }
        };
    IOException thrown = assertThrows(IOException.class, () -> evaluator.eval(unreadable));

    assertThat(thrown).isSameInstanceAs(failure);
    assertThat(evaluator.lastMetadata().outcome())
        .isEqualTo(EvaluationMetadata.Outcome.INTERNAL);
  }

}
