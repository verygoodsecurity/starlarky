package com.verygood.security.larky.modules.vgs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import com.verygood.security.larky.ModuleSupplier;
import com.verygood.security.larky.console.testing.TestingConsole;
import com.verygood.security.larky.jsr223.LarkyScriptContext;
import com.verygood.security.larky.jsr223.LarkyScriptEngine;
import com.verygood.security.larky.modules.vgs.metrics.spi.LarkyMetrics;
import com.verygood.security.larky.modules.vgs.nts.spi.NetworkTokenService;
import com.verygood.security.larky.modules.vgs.vault.spi.LarkyVault;
import com.verygood.security.larky.runtime.EvaluationSettings;
import com.verygood.security.larky.parser.InMemMapBackedStarFile;
import com.verygood.security.larky.parser.LarkyScript;
import com.verygood.security.larky.parser.ParsedStarFile;
import com.verygood.security.larky.runtime.LarkyEvaluator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.script.ScriptException;
import javax.script.SimpleBindings;
import net.starlark.java.eval.Dict;
import org.junit.Test;

/**
 * A host gives a run its own {@code @vgs//vault}; without one the vault found with ServiceLoader answers, which in
 * these tests is the in-memory {@code DefaultVault}.
 */
public class ModuleProvidersTest {

  /** A vault whose every answer names it, so a test can tell which vault a call reached. */
  private record NamedVault(String name) implements LarkyVault {

    @Override
    public Object redact(Object value, Object storage, Object format, List<Object> tags, Object decoratorConfig) {
      return name + "-alias";
    }

    @Override
    public Object reveal(Object value, Object storage) {
      return name + ":" + value + (storage instanceof String s ? "@" + s : "");
    }

    @Override
    public void delete(Object value, Object storage) {
    }

    @Override
    public Object sign(String keyId, String message, String algorithm) {
      return name;
    }

    @Override
    public Object verify(String keyId, String message, String signature, String algorithm) {
      return name;
    }
  }

  private static ModuleProviders vault(String name) {
    return ModuleProviders.of().with(LarkyVault.class, new NamedVault(name));
  }

  // As a JSR-223 host does: the providers in the settings of the engine's LarkyScriptContext.
  private static Object eval(ModuleProviders providers, String... lines) throws ScriptException {
    final LarkyScriptEngine engine = new LarkyScriptEngine();
    final LarkyScriptContext context = new LarkyScriptContext();
    context.setSettings(EvaluationSettings.builder().moduleProviders(providers).build());
    engine.setContext(context);
    final ParsedStarFile result = (ParsedStarFile) engine.eval(String.join("\n", lines) + "\n", new SimpleBindings());
    return result.getGlobalEnvironmentVariable("out", Object.class);
  }

  @Test
  public void aRunGivenAVaultRevealsThroughIt() throws Exception {
    assertEquals("given:tok", eval(vault("given"),
        "load('@vgs//vault', 'vault')",
        "out = vault.reveal('tok')"));
  }

  @Test
  public void aRunGivenAVaultThroughLarkyScriptRevealsThroughIt() throws Exception {
    final ParsedStarFile result = new LarkyScript(
        ModuleSupplier.CORE_MODULES,
        LarkyScript.StarlarkMode.STRICT,
        Map.of(),
        EvaluationSettings.builder().moduleProviders(vault("given")).build())
        .evaluate(InMemMapBackedStarFile.createStarFile("main.star",
            "load('@vgs//vault', 'vault')\nout = vault.reveal('tok')\n"), new TestingConsole());
    assertEquals("given:tok", result.getGlobalEnvironmentVariable("out", Object.class));
  }

  @Test
  public void aRunWithoutOneUsesTheServiceLoaderVault() throws Exception {
    assertEquals("4111111111111111", eval(ModuleProviders.NONE,
        "load('@vgs//vault', 'vault')",
        "out = vault.reveal(vault.redact('4111111111111111'))"));
  }

  @Test
  public void theModuleStillChecksTheArgumentsForAGivenVault() {
    final ScriptException e = assertThrows(ScriptException.class,
        () -> eval(vault("given"),
            "load('@vgs//vault', 'vault')",
            "out = vault.reveal('tok', storage='bogus')"));
    assertTrue(e.getMessage(), e.getMessage().contains("Storage 'bogus' not found"));
  }

  @Test
  public void theGivenVaultGetsTheStorageInLowercaseAsTheModuleAlwaysPassedIt() throws Exception {
    assertEquals("given:tok@volatile", eval(vault("given"),
        "load('@vgs//vault', 'vault')",
        "out = vault.reveal('tok', storage='VOLATILE')"));
  }

  @Test
  public void eachEvaluationRevealsThroughItsOwnVault() throws Exception {
    final String[] script = {"load('@vgs//vault', 'vault')", "out = vault.reveal('t')"};

    assertEquals("first:t", eval(vault("first"), script));
    assertEquals("second:t", eval(vault("second"), script));
    // an evaluation without providers gets the ServiceLoader vault, not the previous evaluation's
    assertEquals("t", eval(ModuleProviders.NONE, script));
  }

  @Test
  public void javaCallersOfTheModuleStillGetTheServiceLoaderVault() throws Exception {
    final com.verygood.security.larky.modules.VaultModule module = new com.verygood.security.larky.modules.VaultModule();
    assertEquals("plain", module.reveal("plain", net.starlark.java.eval.Starlark.NONE));
  }

  /** A network token service whose token names it. */
  private record NamedNetworkTokens(String name) implements NetworkTokenService {

    @Override
    public Optional<NetworkToken> getNetworkToken(GetNetworkTokenRequest request) {
      return Optional.of(NetworkToken.builder().token(name + ":" + request.getPanAlias()).expireMonth(12)
          .expireYear(2030).cryptogramValue("c").cryptogramEci("05").cryptogramType("TAVV").build());
    }
  }

  /** Metrics that record what each track call gave them. */
  private record RecordingMetrics(List<String> tracked) implements LarkyMetrics {

    @Override
    public void track(Object amount, Object bin, Object currency, Object psp, Object result, Object type,
                      Dict<String, String> attributes) {
      tracked.add(amount + "/" + bin + "/" + currency + "/" + psp + "/" + result + "/" + type + "/" + attributes);
    }
  }

  private static final String GET_NETWORK_TOKEN = "out = nts.get_network_token(pan='tok_pan', cvv='123', amount='1',"
      + " currency_code='USD', cryptogram_type='TAVV', vgs_merchant_id='')['token']";

  @Test
  public void aRunGivenANetworkTokenServiceAsksIt() throws Exception {
    assertEquals("given:tok_pan", eval(
        ModuleProviders.of().with(NetworkTokenService.class, new NamedNetworkTokens("given")),
        "load('@vgs//nts', 'nts')",
        GET_NETWORK_TOKEN));
  }

  @Test
  public void aRunWithoutANetworkTokenServiceAsksTheServiceLoaderOne() throws Exception {
    final Object token = eval(vault("other"), "load('@vgs//nts', 'nts')", GET_NETWORK_TOKEN);
    assertTrue(String.valueOf(token), !String.valueOf(token).startsWith("given"));
  }

  @Test
  public void aRunGivenMetricsTracksWithThem() throws Exception {
    final List<String> tracked = new ArrayList<>();
    eval(ModuleProviders.of().with(LarkyMetrics.class, new RecordingMetrics(tracked)),
        "load('@vgs//metrics', 'metrics')",
        "metrics.track(amount='10', bin='411111', currency='USD', psp='adyen', result='ok', type='auth', k='v')",
        "out = None");
    assertEquals(List.of("10/411111/USD/adyen/ok/auth/{\"k\": \"v\"}"), tracked);
  }

  @Test
  public void eachEvaluationTracksWithItsOwnMetrics() throws Exception {
    final List<String> first = new ArrayList<>();
    final List<String> second = new ArrayList<>();
    eval(ModuleProviders.of().with(LarkyMetrics.class, new RecordingMetrics(first)),
        "load('@vgs//metrics', 'metrics')", "metrics.track(amount='1')", "out = None");
    eval(ModuleProviders.of().with(LarkyMetrics.class, new RecordingMetrics(second)),
        "load('@vgs//metrics', 'metrics')", "metrics.track(amount='2')", "metrics.track(amount='3')", "out = None");
    eval(vault("other"), "load('@vgs//metrics', 'metrics')", "metrics.track(amount='4')", "out = None");
    assertEquals(1, first.size());
    assertEquals(2, second.size());
  }

  @Test
  public void onlyTheModulesProviderTypesAreTaken() {
    assertThrows(IllegalArgumentException.class, () -> ModuleProviders.of().with(String.class, "x"));
    assertThrows(IllegalArgumentException.class, () -> ModuleProviders.of().with(LarkyVault.class, null));
  }

  @Test
  public void givingATypeAgainReplacesIt() {
    final ModuleProviders providers = vault("first").with(LarkyVault.class, new NamedVault("second"));
    assertEquals("second", ((NamedVault) providers.get(LarkyVault.class).orElseThrow()).name());
  }
}
