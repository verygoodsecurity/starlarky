package com.verygood.security.larky.runtime;

import static com.google.common.truth.Truth.assertThat;

import com.google.common.hash.Hashing;
import com.verygood.security.larky.console.testing.TestingConsole;
import com.verygood.security.larky.parser.InMemMapBackedStarFile;
import com.verygood.security.larky.parser.LarkyScript;
import java.nio.charset.StandardCharsets;
import net.starlark.java.eval.Starlark;
import net.starlark.java.eval.Tuple;
import org.junit.Test;

public class NumberInitializationTest {
  @Test
  public void loadingNumberPreservesThePrimeTableWithFewerSteps() throws Exception {
    var script = new LarkyScript(LarkyScript.StarlarkMode.STRICT);
    var evaluator = new LarkyEvaluator(
        script, script.getModuleSet(), new TestingConsole(), new ModuleCache(false));
    var result = evaluator.eval(InMemMapBackedStarFile.createStarFile("import_number.star", """
        load("@vendor//Crypto/Util/number", "sieve_base")
        table = sieve_base
        """));

    Object table = result.module().getGlobal("table");
    assertThat(table).isInstanceOf(Tuple.class);
    assertThat(Starlark.isImmutable(table)).isTrue();
    String repr = Starlark.repr(table, evaluator.getLarkySemantics());
    assertThat(Hashing.sha256().hashString(repr, StandardCharsets.UTF_8).toString())
        .isEqualTo("aaa763f86d398ef3ca077ba352a0f070d6acfb1fac5cf53372789d7de003f26c");
    // The original table took 10,000 steps just to evaluate the integer literals.
    assertThat(evaluator.lastMetadata().libraryInitSteps()).isLessThan(2_000L);
  }
}
