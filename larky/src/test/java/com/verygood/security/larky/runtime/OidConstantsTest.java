package com.verygood.security.larky.runtime;

import static com.google.common.truth.Truth.assertThat;
import static org.junit.Assert.assertThrows;

import com.verygood.security.larky.console.testing.TestingConsole;
import com.verygood.security.larky.parser.InMemMapBackedStarFile;
import com.verygood.security.larky.parser.LarkyScript;
import net.starlark.java.eval.StarlarkEvalWrapper;
import org.junit.Test;

public class OidConstantsTest {
  private static final String LOAD = """
      load("@vendor//cryptography/hazmat/_oid", "oid")
      """;

  @Test
  public void shippedConstantsMatchTheValidatingConstructor() throws Exception {
    var evaluator = newEvaluator();
    var result =
        evaluator.eval(InMemMapBackedStarFile.createStarFile("oid_constants_test.star", LOAD + """
            groups = [
                oid.ExtensionOID, oid.OCSPExtensionOID, oid.CRLEntryExtensionOID,
                oid.NameOID, oid.SignatureAlgorithmOID, oid.ExtendedKeyUsageOID,
                oid.AuthorityInformationAccessOID, oid.SubjectInformationAccessOID,
                oid.CertificatePoliciesOID, oid.AttributeOID,
            ]
            def mismatches():
                result = []
                for group in groups:
                    for name in dir(group):
                        if not name.startswith("_"):
                            constant = getattr(group, name)
                            parsed = oid.ObjectIdentifier(constant._dotted_string)
                            if constant._dotted_string != parsed._dotted_string:
                                result.append(name)
                return result
            failures = mismatches()
            common_name = oid._OID_NAMES[oid.NameOID.COMMON_NAME]
            """));
    assertThat((Iterable<?>) result.module().getGlobal("failures")).isEmpty();
    assertThat(result.module().getGlobal("common_name")).isEqualTo("commonName");
  }

  @Test
  public void loadingBuildsFreshValuesWithoutRepeatingValidation() throws Exception {
    var file = InMemMapBackedStarFile.createStarFile("oid_load_test.star", LOAD + """
        common_name = oid.NameOID.COMMON_NAME
        """);
    var evaluator = newEvaluator();
    var first = evaluator.eval(file).module();
    var second = newEvaluator().eval(file).module();
    assertThat(first.getGlobal("common_name")).isNotSameInstanceAs(second.getGlobal("common_name"));
    // Revalidating every shipped OID takes over 44,000 steps in this fixture.
    assertThat(evaluator.lastMetadata().libraryInitSteps()).isLessThan(30_000L);
  }

  @Test
  public void validatesOidsSuppliedAtRuntime() {
    var file = InMemMapBackedStarFile.createStarFile("invalid_oid_test.star", LOAD + """
        result = oid.ObjectIdentifier("1.40")
        """);
    var error =
        assertThrows(StarlarkEvalWrapper.Exc.RuntimeEvalException.class, () -> newEvaluator().eval(file));
    assertThat(error).hasMessageThat().contains("second node outside valid range");
  }

  private static LarkyEvaluator newEvaluator() {
    var script = new LarkyScript(LarkyScript.StarlarkMode.STRICT);
    return new LarkyEvaluator(script, script.getModuleSet(), new TestingConsole(), new ModuleCache(false));
  }
}
