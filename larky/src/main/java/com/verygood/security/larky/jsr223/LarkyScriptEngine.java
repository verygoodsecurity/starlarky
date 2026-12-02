package com.verygood.security.larky.jsr223;

import com.verygood.security.larky.console.StreamWriterConsole;
import com.verygood.security.larky.runtime.EvaluationSettings;
import com.verygood.security.larky.runtime.LarkyEvaluator;
import com.verygood.security.larky.parser.ParsedStarFile;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.io.StringWriter;
import java.io.Writer;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import javax.annotation.Nonnull;
import javax.script.Bindings;
import javax.script.Compilable;
import javax.script.CompiledScript;
import javax.script.Invocable;
import javax.script.ScriptContext;
import javax.script.ScriptEngine;
import javax.script.ScriptEngineFactory;
import javax.script.ScriptException;
import javax.script.SimpleBindings;
import javax.script.SimpleScriptContext;
import net.starlark.java.eval.StarlarkCallable;
import net.starlark.java.eval.StarlarkThread;

public class LarkyScriptEngine implements Compilable, Invocable, ScriptEngine {

  /** Engine property for script name. */
  public static final String SCRIPT_NAME = "larky.scriptName";

  /**
   * Engine property: a {@code Map<String, String>} of other files, by name, that the script may
   * load() (e.g. {@code load("larky", "process")} for "larky.star"). Each loads into its own module, so its
   * top-level names cannot collide with the script's.
   */
  public static final String MODULES = "larky.modules";

  /**
   * Engine property: a String (e.g. a tenant ID) that separates the cached compiled programs of
   * the {@link #MODULES} files. A loaded file is only reused from the cache by evaluations with the
   * same namespace, even when its name and source are identical. The evaluated script itself is
   * cached without it.
   */
  public static final String CACHE_NAMESPACE = "larky.cacheNamespace";

  /** What an engine does with the {@code GLOBAL_SCOPE} bindings of a context it is given. */
  public enum GlobalScope {

    /**
     * As JSR-223 describes them: a script reads their names (its engine scope wins over them), a script's top-level
     * value of a name already in them is written back to them, and the engine's settings are also looked up in them.
     * A {@code ScriptEngineManager} gives every engine it makes one shared global scope, so all of this reaches every
     * script and every call of every engine of that manager.
     */
    JSR223,

    /**
     * Refused: {@code compile} and {@code eval} throw {@link LarkyGlobalScopeRefusedException} for a context whose
     * global scope has any binding, and otherwise never read nor write it. A run's values go in its engine scope;
     * nothing reaches a script that its host did not give that run.
     */
    REFUSE
  }

  /** Makes a {@link LarkyScriptEngine}; {@code new LarkyScriptEngine()} is {@code builder().build()}. */
  public static final class Builder {

    private GlobalScope globalScope = GlobalScope.JSR223;
    private boolean verbose;

    private Builder() {
    }

    /** What the engine does with a context's global scope; {@link GlobalScope#JSR223} by default. */
    public Builder globalScope(GlobalScope globalScope) {
      this.globalScope = Objects.requireNonNull(globalScope, "globalScope");
      return this;
    }

    /** Includes the Starlark source location in print output when enabled. */
    public Builder verbose(boolean verbose) {
      this.verbose = verbose;
      return this;
    }

    public LarkyScriptEngine build() {
      return new LarkyScriptEngine(globalScope, verbose);
    }
  }

  private final GlobalScope globalScope;
  private final boolean verbose;

  private ScriptContext context = new LarkyScriptContext();

  /** An engine with the JSR-223 global scope ({@link GlobalScope#JSR223}). */
  public LarkyScriptEngine() {
    this(GlobalScope.JSR223, false);
  }

  private LarkyScriptEngine(GlobalScope globalScope, boolean verbose) {
    this.globalScope = globalScope;
    this.verbose = verbose;
  }

  public static Builder builder() {
    return new Builder();
  }

  public GlobalScope globalScope() {
    return globalScope;
  }

  /**
   * The global-scope bindings of {@code context} as this engine uses them: as they are ({@link GlobalScope#JSR223}),
   * or none ({@link GlobalScope#REFUSE}), after refusing a context whose global scope has any binding.
   */
  Bindings globalBindings(ScriptContext context) throws LarkyGlobalScopeRefusedException {
    final Bindings global = context.getBindings(ScriptContext.GLOBAL_SCOPE);
    if (globalScope == GlobalScope.JSR223) {
      return global;
    }
    if (global != null && !global.isEmpty()) {
      throw new LarkyGlobalScopeRefusedException(global.keySet());
    }
    return null;
  }

  /** Refuses {@code context} if this engine refuses its global scope; see {@link #globalBindings}. */
  void checkGlobalScope(ScriptContext context) throws LarkyGlobalScopeRefusedException {
    globalBindings(context);
  }

  /** The engine setting {@code name} of a context: from either scope, or only the engine scope when refused. */
  private Object setting(ScriptContext context, String name) {
    return globalScope == GlobalScope.JSR223
        ? context.getAttribute(name)
        : context.getAttribute(name, ScriptContext.ENGINE_SCOPE);
  }

  /**
   * Compiles the script (source represented as a <code>String</code>) for later execution.
   *
   * <p>The script is parsed and resolved once, and cached for efficient repeated execution.
   *
   * @param script The source of the script, represented as a <code>String</code>.
   * @return An instance of a subclass of <code>CompiledScript</code> to be executed later using one
   * of the <code>eval</code> methods of <code>CompiledScript</code>.
   * @throws ScriptException if compilation fails.
   * @throws NullPointerException if the argument is null.
   * @throws LarkyGlobalScopeRefusedException if this engine refuses its context's global scope
   *     ({@link GlobalScope#REFUSE})
   */
  @Override
  public CompiledScript compile(String script) throws ScriptException {
    return compile(script, getScriptName(context), context);
  }

  /**
   * Compiles the script with a specified name.
   *
   * @param script The source of the script.
   * @param scriptName The name of the script for error reporting.
   * @return A compiled script ready for execution.
   * @throws ScriptException if compilation fails.
   * @throws LarkyGlobalScopeRefusedException if this engine refuses its context's global scope
   *     ({@link GlobalScope#REFUSE})
   */
  public LarkyCompiledScript compile(String script, String scriptName) throws ScriptException {
    return compile(script, scriptName, context);
  }

  /** Compiles the script with the settings of {@code context}, which must be one this engine accepts. */
  private LarkyCompiledScript compile(String script, String scriptName, ScriptContext context)
      throws ScriptException {
    checkGlobalScope(context);
    LarkyCompiledScript compiledScript = new LarkyCompiledScript(this);
    if (setting(context, MODULES) instanceof java.util.Map<?, ?> modules) {
      java.util.Map<String, String> files = new java.util.LinkedHashMap<>();
      modules.forEach((name, text) -> files.put(String.valueOf(name), String.valueOf(text)));
      compiledScript.setModules(files);
    }
    if (setting(context, CACHE_NAMESPACE) instanceof String namespace) {
      compiledScript.setCacheNamespace(namespace);
    }

    compiledScript.compile(script, scriptName);

    // Set reader for backward compatibility, on the engine's own context only: eval leaves a caller's context as it was
    if (context == this.context) {
      context.setReader(getScriptReader(script));
    }

    return compiledScript;
  }

  private String getScriptName(ScriptContext context) {
    Object nameObj = setting(context, SCRIPT_NAME);
    if (nameObj instanceof String) {
      return (String) nameObj;
    }
    return "larky.star";
  }

  /**
   * Compiles the script (source read from <code>Reader</code>) for later execution.  Functionality
   * is identical to
   * <code>compile(String)</code> other than the way in which the source is
   * passed.
   *
   * @param script The reader from which the script source is obtained.
   * @return An instance of a subclass of <code>CompiledScript</code> to be executed later using one
   * of its <code>eval</code> methods of <code>CompiledScript</code>.
   * @throws ScriptException      if compilation fails.
   * @throws NullPointerException if argument is null.
   * @throws LarkyGlobalScopeRefusedException if this engine refuses its context's global scope
   *     ({@link GlobalScope#REFUSE})
   */
  @Override
  public CompiledScript compile(Reader script) throws ScriptException {
    return compile(readScript(script));
  }

  private String readScript(Reader reader) throws ScriptException {
    try {
        StringBuilder s = new StringBuilder();
        BufferedReader bufferedReader = new BufferedReader(reader);
        String line;
        while ((line = bufferedReader.readLine()) != null) {
            s.append(line);
            s.append("\n");
        }
        return s.toString();
    } catch (IOException e) {
        throw new ScriptException(e);
    }
  }

  /**
   * Causes the immediate execution of the script whose source is the String passed as the first
   * argument.  The script may be reparsed or recompiled before execution.  State left in the engine
   * from previous executions, including variable values and compiled procedures may be visible
   * during this execution.
   *
   * @param script  The script to be executed by the script engine.
   * @param context A <code>ScriptContext</code> exposing sets of attributes in different scopes.
   *                The meanings of the scopes <code>ScriptContext.GLOBAL_SCOPE</code>, and
   *                <code>ScriptContext.ENGINE_SCOPE</code> are defined in the specification.
   *                <br><br>
   *                The <code>ENGINE_SCOPE</code> <code>Bindings</code> of the
   *                <code>ScriptContext</code> contains the bindings of scripting variables to
   *                application objects to be used during this script execution.
   * @return The value returned from the execution of the script.
   * @throws ScriptException      if an error occurs in script. ScriptEngines should create and
   *                              throw
   *                              <code>ScriptException</code> wrappers for checked Exceptions
   *                              thrown by underlying scripting
   *                              implementations.
   * @throws NullPointerException if either argument is null.
   * @throws LarkyGlobalScopeRefusedException if this engine refuses {@code context}'s global scope
   *     ({@link GlobalScope#REFUSE})
   */
  @Override
  public Object eval(String script, ScriptContext context) throws ScriptException {
    // the given context governs compiling and running: its global scope, settings and writer
    return compile(script, getScriptName(context), context).eval(context);
  }

  /**
   * Same as <code>eval(String, ScriptContext)</code> where the source of the script is read from a
   * <code>Reader</code>.
   *
   * @param reader  The source of the script to be executed by the script engine.
   * @param context The <code>ScriptContext</code> passed to the script engine.
   * @return The value returned from the execution of the script.
   * @throws ScriptException      if an error occurs in script. ScriptEngines should create and
   *                              throw
   *                              <code>ScriptException</code> wrappers for checked Exceptions
   *                              thrown by underlying scripting
   *                              implementations.
   * @throws NullPointerException if either argument is null.
   * @throws LarkyGlobalScopeRefusedException if this engine refuses {@code context}'s global scope
   *     ({@link GlobalScope#REFUSE})
   */
  @Override
  public Object eval(Reader reader, ScriptContext context) throws ScriptException {
    return eval(readScript(reader), context);
  }

  /**
   * Executes the specified script.  The default <code>ScriptContext</code> for the
   * <code>ScriptEngine</code> is used.
   *
   * @param script The script language source to be executed.
   * @return The value returned from the execution of the script.
   * @throws ScriptException      if an error occurs in script. ScriptEngines should create and
   *                              throw
   *                              <code>ScriptException</code> wrappers for checked Exceptions
   *                              thrown by underlying scripting
   *                              implementations.
   * @throws NullPointerException if the argument is null.
   * @throws LarkyGlobalScopeRefusedException if this engine refuses its context's global scope
   *     ({@link GlobalScope#REFUSE})
   */
  @Override
  public Object eval(String script) throws ScriptException {
    return eval(script, getContext());
  }

  /**
   * Same as <code>eval(String)</code> except that the source of the script is provided as a
   * <code>Reader</code>
   *
   * @param reader The source of the script.
   * @return The value returned by the script.
   * @throws ScriptException      if an error occurs in script. ScriptEngines should create and
   *                              throw
   *                              <code>ScriptException</code> wrappers for checked Exceptions
   *                              thrown by underlying scripting
   *                              implementations.
   * @throws NullPointerException if the argument is null.
   * @throws LarkyGlobalScopeRefusedException if this engine refuses its context's global scope
   *     ({@link GlobalScope#REFUSE})
   */
  @Override
  public Object eval(Reader reader) throws ScriptException {
    return eval(readScript(reader));
  }

  /**
   * Executes the script using the <code>Bindings</code> argument as the <code>ENGINE_SCOPE</code>
   * <code>Bindings</code> of the <code>ScriptEngine</code> during the script execution.  The
   * <code>Reader</code>, <code>Writer</code> and non-<code>ENGINE_SCOPE</code>
   * <code>Bindings</code> of the
   * default <code>ScriptContext</code> are used. The <code>ENGINE_SCOPE</code>
   * <code>Bindings</code> of the <code>ScriptEngine</code> is not changed, and its
   * mappings are unaltered by the script execution.
   *
   * @param script The source for the script.
   * @param n      The <code>Bindings</code> of attributes to be used for script execution.
   * @return The value returned by the script.
   * @throws ScriptException      if an error occurs in script. ScriptEngines should create and
   *                              throw
   *                              <code>ScriptException</code> wrappers for checked Exceptions
   *                              thrown by underlying scripting
   *                              implementations.
   * @throws NullPointerException if either argument is null.
   * @throws LarkyGlobalScopeRefusedException if this engine refuses its context's global scope
   *     ({@link GlobalScope#REFUSE})
   */
  @Override
  public Object eval(String script, Bindings n) throws ScriptException {
    CompiledScript compile = compile(script);
    return compile.eval(n);
  }

  /**
   * Same as <code>eval(String, Bindings)</code> except that the source of the script is provided as
   * a <code>Reader</code>.
   *
   * @param reader The source of the script.
   * @param n      The <code>Bindings</code> of attributes.
   * @return The value returned by the script.
   * @throws ScriptException      if an error occurs in script. ScriptEngines should create and
   *                              throw
   *                              <code>ScriptException</code> wrappers for checked Exceptions
   *                              thrown by underlying scripting
   *                              implementations.
   * @throws NullPointerException if either argument is null.
   * @throws LarkyGlobalScopeRefusedException if this engine refuses its context's global scope
   *     ({@link GlobalScope#REFUSE})
   */
  @Override
  public Object eval(Reader reader, Bindings n) throws ScriptException {
    return eval(readScript(reader), n);
  }

  /**
   * Sets a key/value pair in the state of the ScriptEngine that may either create a Java Language
   * Binding to be used in the execution of scripts or be used in some other way, depending on
   * whether the key is reserved.  Must have the same effect as
   * <code>getBindings(ScriptContext.ENGINE_SCOPE).put</code>.
   *
   * @param key   The name of named value to add
   * @param value The value of named value to add.
   * @throws NullPointerException     if key is null.
   * @throws IllegalArgumentException if key is empty.
   */
  @Override
  public void put(String key, Object value) {
    getBindings(ScriptContext.ENGINE_SCOPE).put(key, value);
  }

  /**
   * Retrieves a value set in the state of this engine.  The value might be one which was set using
   * <code>setValue</code> or some other value in the state of the <code>ScriptEngine</code>,
   * depending on the implementation.  Must have the same effect as <code>getBindings(ScriptContext.ENGINE_SCOPE).get</code>
   *
   * @param key The key whose value is to be returned
   * @return the value for the given key
   * @throws NullPointerException     if key is null.
   * @throws IllegalArgumentException if key is empty.
   */
  @Override
  public Object get(String key) {
    return getBindings(ScriptContext.ENGINE_SCOPE).get(key);
  }

  /**
   * Returns a scope of named values.  The possible scopes are:
   * <br><br>
   * <ul>
   * <li><code>ScriptContext.GLOBAL_SCOPE</code> - The set of named values representing global
   * scope. If this <code>ScriptEngine</code> is created by a <code>ScriptEngineManager</code>,
   * then the manager sets global scope bindings. This may be <code>null</code> if no global
   * scope is associated with this <code>ScriptEngine</code></li>
   * <li><code>ScriptContext.ENGINE_SCOPE</code> - The set of named values representing the state of
   * this <code>ScriptEngine</code>.  The values are generally visible in scripts using
   * the associated keys as variable names.</li>
   * <li>Any other value of scope defined in the default <code>ScriptContext</code> of the <code>ScriptEngine</code>.
   * </li>
   * </ul>
   * <br><br>
   * The <code>Bindings</code> instances that are returned must be identical to those returned by the
   * <code>getBindings</code> method of <code>ScriptContext</code> called with corresponding arguments on
   * the default <code>ScriptContext</code> of the <code>ScriptEngine</code>.
   *
   * @param scope Either <code>ScriptContext.ENGINE_SCOPE</code> or <code>ScriptContext.GLOBAL_SCOPE</code>
   *              which specifies the <code>Bindings</code> to return.  Implementations of
   *              <code>ScriptContext</code> may define additional scopes.  If the default
   *              <code>ScriptContext</code> of the <code>ScriptEngine</code> defines additional
   *              scopes, any of them can be passed to get the corresponding <code>Bindings</code>.
   * @return The <code>Bindings</code> with the specified scope.
   * @throws IllegalArgumentException if specified scope is invalid
   */
  @Override
  public Bindings getBindings(int scope) {
    return getContext().getBindings(scope);
  }

  /**
   * Sets a scope of named values to be used by scripts.  The possible scopes are:
   * <br><br>
   * <ul>
   * <li><code>ScriptContext.ENGINE_SCOPE</code> - The specified <code>Bindings</code> replaces the
   * engine scope of the <code>ScriptEngine</code>.
   * </li>
   * <li><code>ScriptContext.GLOBAL_SCOPE</code> - The specified <code>Bindings</code> must be visible
   * as the <code>GLOBAL_SCOPE</code>.
   * </li>
   * <li>Any other value of scope defined in the default <code>ScriptContext</code> of the <code>ScriptEngine</code>.
   * </li>
   * </ul>
   * <br><br>
   * The method must have the same effect as calling the <code>setBindings</code> method of
   * <code>ScriptContext</code> with the corresponding value of <code>scope</code> on the default
   * <code>ScriptContext</code> of the <code>ScriptEngine</code>.
   *
   * @param bindings The <code>Bindings</code> for the specified scope.
   * @param scope    The specified scope.  Either <code>ScriptContext.ENGINE_SCOPE</code>,
   *                 <code>ScriptContext.GLOBAL_SCOPE</code>, or any other valid value of scope.
   * @throws IllegalArgumentException if the scope is invalid
   * @throws NullPointerException     if the bindings is null and the scope is
   *                                  <code>ScriptContext.ENGINE_SCOPE</code>
   */
  @Override
  public void setBindings(Bindings bindings, int scope) {
    getContext().setBindings(bindings, scope);
  }

  /**
   * Returns an uninitialized <code>Bindings</code>.
   *
   * @return A <code>Bindings</code> that can be used to replace the state of this
   * <code>ScriptEngine</code>.
   **/
  @Override
  public Bindings createBindings() {
    //TODO(mahmoud): Should we return this as a StarlarkValue?
    return new SimpleBindings();
  }

  /**
   * Returns the default <code>ScriptContext</code> of the <code>ScriptEngine</code> whose Bindings,
   * Reader and Writers are used for script executions when no <code>ScriptContext</code> is
   * specified.
   *
   * @return The default <code>ScriptContext</code> of the <code>ScriptEngine</code>.
   */
  @Override
  public ScriptContext getContext() {
    return context;
  }

  /**
   * Sets the default <code>ScriptContext</code> of the <code>ScriptEngine</code> whose Bindings,
   * Reader and Writers are used for script executions when no <code>ScriptContext</code> is
   * specified.
   *
   * @param context A <code>ScriptContext</code> that will replace the default
   *                <code>ScriptContext</code> in the <code>ScriptEngine</code>.
   * @throws NullPointerException if context is null.
   */
  @Override
  public void setContext(@Nonnull ScriptContext context) {
    Objects.requireNonNull(context);
    this.context = context;
  }

  /**
   * Returns a <code>ScriptEngineFactory</code> for the class to which this
   * <code>ScriptEngine</code> belongs.
   *
   * @return The <code>ScriptEngineFactory</code>
   */
  @Override
  public ScriptEngineFactory getFactory() {
    return new LarkyScriptEngineFactory();
  }

  private Reader getScriptReader(String script) {
    return new StringReader(script);
  }

  /**
   * Calls the function {@code name} that an earlier {@code eval} with this engine's context defined (eval leaves a
   * script's globals in the context's bindings), on a thread of its own. Its print goes to the context's writer, and the
   * step limit and expiration from the script context apply as they do to eval. Its result is a Starlark value, frozen when the
   * call ends.
   */
  @Override
  public Object invokeFunction(String name, Object... args) throws ScriptException, NoSuchMethodException {
    ScriptContext callContext = context;
    var bindings = invocationBindings(callContext);
    StarlarkCallable function = function(name, bindings);
    startInvocation(callContext);
    return LarkyCalls.call(function, args, console(LarkyCalls.writer(callContext)), bindings, callContext);
  }

  /**
   * Calls a method on an evaluated Starlark value. A {@link ParsedStarFile} receiver selects
   * a global function from that file. The engine's current context supplies the call settings
   * and log writer.
   */
  @Override
  public Object invokeMethod(Object thiz, String name, Object... args)
      throws ScriptException, NoSuchMethodException {
    return invokeMethodWithContext(context, thiz, name, args);
  }

  /**
   * Invokes using the given context for settings and logs. A Larky context receives this call's
   * metadata. The result's mutability closes when the call returns.
   */
  public Object invokeMethodWithContext(ScriptContext callContext, Object thiz, String name, Object... args)
      throws ScriptException, NoSuchMethodException {
    var bindings = invocationBindings(callContext);
    return LarkyCalls.call(thread -> LarkyCalls.method(thread, thiz, name), args,
        console(LarkyCalls.writer(callContext)), bindings, callContext);
  }

  /**
   * Invokes on a caller-owned Starlark thread. The caller configures the thread, uses it on one
   * Java thread at a time, and closes its mutability after it finishes handling live values.
   */
  public Object invokeMethodInScope(StarlarkThread thread, Object thiz, String name, Object... args)
      throws ScriptException, NoSuchMethodException {
    return LarkyCalls.callMethodInScope(thread, thiz, name, args);
  }

  @Override
  public <T> T getInterface(Class<T> type) {
    final Map<String, Object> bindings = bindings(context);
    return LarkyCalls.proxy(type, name -> bindings.get(name) instanceof StarlarkCallable, this::invokeFunction);
  }

  @Override
  public <T> T getInterface(Object thiz, Class<T> type) {
    if (thiz == null) {
      throw new IllegalArgumentException("thiz is null");
    }
    final ScriptContext callContext = context;
    final StreamWriterConsole console = console(LarkyCalls.writer(callContext));
    final EvaluationSettings settings =
        callContext instanceof LarkyScriptContext larky ? larky.getSettings() : EvaluationSettings.NONE;
    return LarkyCalls.proxy(type,
        name -> LarkyCalls.hasMethod(thiz, name, console, settings),
        (name, args) -> invokeMethod(thiz, name, args));
  }

  private static StarlarkCallable function(String name, Map<String, Object> bindings) throws NoSuchMethodException {
    if (bindings.get(name) instanceof StarlarkCallable callable) {
      return callable;
    }
    throw new NoSuchMethodException("no function " + name + " in this engine's bindings; eval a script that defines it");
  }

  /** The context's bindings, engine scope over global scope (global only as this engine reads it). */
  private Map<String, Object> bindings(ScriptContext callContext) {
    final Map<String, Object> bindings = new HashMap<>();
    final Bindings global = globalScope == GlobalScope.JSR223 ? callContext.getBindings(ScriptContext.GLOBAL_SCOPE) : null;
    final Bindings engine = callContext.getBindings(ScriptContext.ENGINE_SCOPE);
    if (global != null) {
      bindings.putAll(global);
    }
    if (engine != null) {
      bindings.putAll(engine);
    }
    return bindings;
  }

  private Map<String, Object> invocationBindings(ScriptContext callContext) throws ScriptException {
    checkGlobalScope(callContext);
    Map<String, Object> bindings = bindings(callContext);
    // refused before the metadata is cleared, as a missing function is
    LarkyEvaluator.refuseRetiredSettings(bindings.keySet());
    return bindings;
  }

  // A call that cannot start (no such function, an unusable context) leaves the context's
  // metadata as it was; one that starts replaces it with its own when it ends.
  private static void startInvocation(ScriptContext callContext) {
    if (callContext instanceof LarkyScriptContext larky) {
      larky.setMetadata(null);
    }
  }

  StreamWriterConsole console(Writer writer) {
    return new StreamWriterConsole(writer, verbose);
  }
}
