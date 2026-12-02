package com.verygood.security.larky.runtime;

import static com.google.common.truth.Truth.assertThat;

import com.verygood.security.larky.console.testing.TestingConsole;
import com.verygood.security.larky.parser.InMemMapBackedStarFile;
import com.verygood.security.larky.parser.LarkyScript;
import org.junit.Test;

public class CcmInitializationTest {
  @Test
  public void importingAesKeepsCcmInitializationSmall() throws Exception {
    var script = new LarkyScript(LarkyScript.StarlarkMode.STRICT);
    var evaluator = new LarkyEvaluator(
        script, script.getModuleSet(), new TestingConsole(), new ModuleCache(false));
    evaluator.eval(InMemMapBackedStarFile.createStarFile("import_number.star", """
        load("@vendor//Crypto/Util/number", "sieve_base")
        """));
    long numberSteps = evaluator.lastMetadata().libraryInitSteps();

    evaluator.eval(InMemMapBackedStarFile.createStarFile("import_aes.star", """
        load("@vendor//Crypto/Cipher/AES", "AES")
        """));

    // Subtract the shared number dependency so its prime table does not dominate the budget.
    long cipherSteps = evaluator.lastMetadata().libraryInitSteps() - numberSteps;
    assertThat(cipherSteps).isLessThan(1_200L);
  }
}
