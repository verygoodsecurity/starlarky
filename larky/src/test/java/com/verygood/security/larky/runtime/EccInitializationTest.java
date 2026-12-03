package com.verygood.security.larky.runtime;

import static com.google.common.truth.Truth.assertThat;
import static org.junit.Assert.assertThrows;

import com.verygood.security.larky.console.testing.TestingConsole;
import com.verygood.security.larky.modules.crypto.PublicKey.ECC.LarkyECCurve;
import com.verygood.security.larky.parser.InMemMapBackedStarFile;
import com.verygood.security.larky.parser.LarkyScript;
import java.util.concurrent.atomic.AtomicInteger;
import net.starlark.java.eval.StarlarkEvalWrapper;
import org.bouncycastle.math.ec.custom.sec.SecP256R1Curve;
import org.junit.Test;

public class EccInitializationTest {
  private static final String LOAD = """
      load("@vendor//Crypto/PublicKey/ECC", "ECC")
      """;

  @Test
  public void importingEccUsesLessWork() throws Exception {
    var evaluator = newEvaluator();
    evaluator.eval(InMemMapBackedStarFile.createStarFile("import_ecc.star", LOAD));
    // Constructing each curve Integer's own methods took 9,242 steps in this import.
    assertThat(evaluator.lastMetadata().libraryInitSteps()).isLessThan(8_500L);
  }

  @Test
  public void eachCurveExposesItsGeneratorAndAliases() throws Exception {
    var evaluator = newEvaluator();
    var result = evaluator.eval(InMemMapBackedStarFile.createStarFile("ecc_curves.star", LOAD + """
        names = ["secp256k1", "p256", "p384", "p521"]
        def generator_matches(name):
            curve = ECC.curves[name]
            return curve.G == ECC.EccPoint(curve.Gx, curve.Gy, name)
        all_generators_match = all([generator_matches(name) for name in names])
        same_alias = id(ECC.curves["P-256"]) == id(ECC.curves["secp256r1"])
        """)).module();
    assertThat(result.getGlobal("all_generators_match")).isEqualTo(true);
    assertThat(result.getGlobal("same_alias")).isEqualTo(true);
  }

  @Test
  public void generatorCopiesCanBeMutatedIndependently() throws Exception {
    var result = newEvaluator().eval(InMemMapBackedStarFile.createStarFile("ecc_generator_copy.star", LOAD + """
        curve = ECC.curves["P-256"]
        def check_generator_copy():
            generator = curve.G
            copy = generator.copy()
            copy.double()
            return (copy == generator * 2, generator == ECC.EccPoint(curve.Gx, curve.Gy))
        matches = check_generator_copy()
        """)).module();
    assertThat((Iterable<?>) result.getGlobal("matches")).containsExactly(true, true).inOrder();
  }

  @Test
  public void curveParametersKeepIntegerBehavior() throws Exception {
    var result = newEvaluator().eval(InMemMapBackedStarFile.createStarFile("ecc_integer.star", LOAD + """
        load("@vendor//Crypto/Math/Numbers", "Integer")
        load("@stdlib//larky", "larky")
        p = ECC.curves["P-256"].p
        def check_parameter():
            copy = Integer(p)
            copy += 1
            return (int(p) + 1 == int(copy), p.size_in_bytes(),
                    p.to_bytes(block_size=32) == Integer(int(p)).to_bytes(32),
                    p == Integer(int(p)), p.__nonzero__ == p.__bool__,
                    larky.partial(p.size_in_bytes)(), type(p.size_in_bytes) == type(check_parameter))
        matches = check_parameter()
        """)).module();
    assertThat(result.getGlobal("matches").toString())
        .isEqualTo("(True, 32, True, True, True, 32, True)");
  }

  @Test
  public void curveParametersStayFrozenWhenAMethodIsBoundByTheCaller() {
    var file = InMemMapBackedStarFile.createStarFile("ecc_frozen_parameter.star", LOAD + """
        ECC.curves["P-256"].p.set(1)
        """);
    var error = assertThrows(StarlarkEvalWrapper.Exc.RuntimeEvalException.class,
        () -> newEvaluator().eval(file));
    assertThat(error).hasMessageThat().contains("Attempting to update a frozen structure");
  }

  @Test
  public void generatorDefersNativeCurveCreationUntilUse() throws Exception {
    var constructions = new AtomicInteger();
    var curve = new LarkyECCurve(() -> {
      constructions.incrementAndGet();
      return new SecP256R1Curve();
    }, "secp256r1");
    var first = curve.generator();
    var second = curve.generator();
    assertThat(constructions.get()).isEqualTo(0);

    assertThat((Object) first.asTuple()).isEqualTo(second.asTuple());
    assertThat(constructions.get()).isEqualTo(1);
    first.twice();
    assertThat((Object) first.asTuple()).isNotEqualTo(second.asTuple());
  }

  private static LarkyEvaluator newEvaluator() {
    var script = new LarkyScript(LarkyScript.StarlarkMode.STRICT);
    return new LarkyEvaluator(script, script.getModuleSet(), new TestingConsole(), new ModuleCache(false));
  }
}
