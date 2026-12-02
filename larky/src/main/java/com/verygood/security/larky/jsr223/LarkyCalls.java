package com.verygood.security.larky.jsr223;

import com.verygood.security.larky.LarkySemantics;
import com.verygood.security.larky.console.Console;
import com.verygood.security.larky.modules.utils.Reporter;
import com.verygood.security.larky.modules.vgs.ModuleProviders;
import com.verygood.security.larky.parser.StarlarkUtil;
import com.verygood.security.larky.runtime.CurrentEvaluation;
import com.verygood.security.larky.runtime.LarkyEvaluator;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import javax.script.ScriptException;
import net.starlark.java.eval.EvalException;
import net.starlark.java.eval.Mutability;
import net.starlark.java.eval.Starlark;
import net.starlark.java.eval.StarlarkCallable;
import net.starlark.java.eval.StarlarkEvalWrapper;
import net.starlark.java.eval.StarlarkFloat;
import net.starlark.java.eval.StarlarkInt;
import net.starlark.java.eval.StarlarkThread;

/**
 * Calls a function of an evaluated script from Java, as {@link javax.script.Invocable} does: on a thread of its own,
 * with the print handler, step limit and expiration the interpreter gives a script's own top level.
 */
final class LarkyCalls {

  /** What a call needs besides its function and arguments. */
  record Limits(@Nullable Long stepLimit, @Nullable Long expirationMs) {

    /** The limits named by these bindings (see {@link LarkyEvaluator#STEP_LIMIT}). */
    static Limits of(Map<String, ?> bindings) {
      return new Limits(asLong(bindings.get(LarkyEvaluator.STEP_LIMIT)),
          asLong(bindings.get(LarkyEvaluator.EXPIRATION_MS)));
    }

    @Nullable
    private static Long asLong(@Nullable Object value) {
      // the interpreter reads these from its bindings with Long.parseLong(value.toString())
      return value == null ? null : Long.parseLong(value.toString());
    }
  }

  /** Runs a call of a function by name. */
  @FunctionalInterface
  interface Invoker {
    Object invoke(String name, Object[] args) throws ScriptException, NoSuchMethodException;
  }

  private LarkyCalls() {
  }

  /** The context's writer, or standard output when it has none. */
  static java.io.Writer writer(javax.script.ScriptContext context) {
    final java.io.Writer writer = context.getWriter();
    return writer != null ? writer : new java.io.PrintWriter(System.out, true);
  }

  /** Finds the function to call, on the thread the call runs on. */
  @FunctionalInterface
  interface Lookup {
    StarlarkCallable find(StarlarkThread thread) throws NoSuchMethodException, EvalException, InterruptedException;
  }

  /** A thread like the one an evaluation's top level gets: print handler, providers, step limit and expiration. */
  private static StarlarkThread newThread(Mutability mu, Console console, Limits limits, ModuleProviders providers) {
    final StarlarkThread thread = StarlarkThread.createTransient(mu, LarkySemantics.LARKY_SEMANTICS);
    final Reporter reporter = new Reporter(console);
    thread.setThreadLocal(Reporter.class, reporter);
    thread.setPrintHandler(reporter::report);
    providers.installOn(thread);
    if (limits.stepLimit() != null) {
      thread.setMaxExecutionSteps(limits.stepLimit());
    }
    if (limits.expirationMs() != null) {
      thread.setExpirationMs(limits.expirationMs());
    }
    return thread;
  }

  /** Calls {@code function}, found without a thread, as {@link #call(Lookup, Object[], Console, Limits, ModuleProviders)}. */
  static Object call(StarlarkCallable function, Object[] args, Console console, Limits limits,
      ModuleProviders providers) throws ScriptException {
    try {
      return call(thread -> function, args, console, limits, providers);
    } catch (NoSuchMethodException e) {
      throw new IllegalStateException(e); // a lookup that returns its function cannot fail to find it
    }
  }

  /**
   * Finds a function with {@code lookup} and calls it with {@code args}, converted to Starlark values as bindings
   * are, on a new thread whose {@code print} goes to {@code console} and whose run gets {@code providers}, as an
   * evaluation's does. The lookup runs on that thread, inside the same {@link CurrentEvaluation} as the call, so a
   * property or {@code __getattr__} that supplies the function runs under the same settings and step budget.
   */
  static Object call(Lookup lookup, Object[] args, Console console, Limits limits, ModuleProviders providers)
      throws ScriptException, NoSuchMethodException {
    final List<Object> starlarkArgs = new ArrayList<>(args == null ? 0 : args.length);
    if (args != null) {
      for (Object arg : args) {
        starlarkArgs.add(StarlarkUtil.valueToStarlark(arg));
      }
    }
    try (Mutability mu = Mutability.create("larky-call")) {
      final StarlarkThread thread = newThread(mu, console, limits, providers);
      try (CurrentEvaluation ignored = CurrentEvaluation.enter(thread)) {
        final StarlarkCallable function = lookup.find(thread);
        return Starlark.call(thread, function, starlarkArgs, Map.of());
      } catch (EvalException e) {
        // as the interpreter reports a script whose top level fails (LarkyEvaluator, then LarkyCompiledScript)
        throw LarkyEvaluationScriptException.of(new StarlarkEvalWrapper.Exc.RuntimeEvalException(e, thread));
      } catch (StarlarkEvalWrapper.Exc.RuntimeEvalException | Starlark.UncheckedEvalException e) {
        throw LarkyEvaluationScriptException.of(e);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new ScriptException(e);
      }
    }
  }

  /** The method {@code name} of the Starlark value {@code thiz}, found on {@code thread}. */
  static StarlarkCallable method(StarlarkThread thread, Object thiz, String name)
      throws NoSuchMethodException, EvalException, InterruptedException {
    if (thiz == null) {
      throw new IllegalArgumentException("no object to call " + name + " on");
    }
    final Object found;
    try {
      found = Starlark.getattr(thread.mutability(), LarkySemantics.LARKY_SEMANTICS, thiz, name, Starlark.NONE);
    } catch (EvalException | Starlark.UncheckedEvalException | StarlarkEvalWrapper.Exc.RuntimeEvalException e) {
      if (thread.getExecutedSteps() >= thread.getMaxExecutionSteps() || thread.isExpired()) {
        throw e; // the budget ran out during the lookup: reported as a failed call
      }
      // the script's own error while looking the method up: the method cannot be found
      final NoSuchMethodException missing = new NoSuchMethodException(Starlark.type(thiz) + " has no method " + name);
      missing.initCause(e.getCause() instanceof EvalException cause ? cause : e);
      throw missing;
    }
    if (found instanceof StarlarkCallable callable) {
      return callable;
    }
    throw new NoSuchMethodException(Starlark.type(thiz) + " has no method " + name);
  }

  /** Whether the Starlark value {@code thiz} has a method {@code name}, looked up as a call would. */
  static boolean hasMethod(Object thiz, String name, Console console, Limits limits, ModuleProviders providers) {
    try (Mutability mu = Mutability.create("larky-lookup")) {
      final StarlarkThread thread = newThread(mu, console, limits, providers);
      try (CurrentEvaluation ignored = CurrentEvaluation.enter(thread)) {
        return method(thread, thiz, name) != null;
      } catch (NoSuchMethodException | EvalException | Starlark.UncheckedEvalException
               | StarlarkEvalWrapper.Exc.RuntimeEvalException e) {
        return false;
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return false;
      }
    }
  }

  /**
   * An implementation of {@code type} whose methods call the functions of the same name, or null when a method of
   * {@code type} has no function ({@link javax.script.Invocable#getInterface}).
   */
  @Nullable
  static <T> T proxy(Class<T> type, Predicate<String> defines, Invoker invoker) {
    if (type == null || !type.isInterface()) {
      throw new IllegalArgumentException("not an interface: " + type);
    }
    for (Method method : type.getMethods()) {
      if (Modifier.isAbstract(method.getModifiers()) && !isObjectMethod(method) && !defines.test(method.getName())) {
        return null;
      }
    }
    final InvocationHandler handler = (proxy, method, args) -> {
      if (method.getDeclaringClass() == Object.class || isObjectMethod(method)) {
        return switch (method.getName()) {
          case "equals" -> proxy == args[0];
          case "hashCode" -> System.identityHashCode(proxy);
          default -> type.getName() + "@larky";
        };
      }
      if (method.isDefault()) {
        return InvocationHandler.invokeDefault(proxy, method, args);
      }
      return toJava(invoker.invoke(method.getName(), args == null ? new Object[0] : args), method);
    };
    return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, handler));
  }

  /**
   * Whether {@code method} is one of Object's public methods; an interface may redeclare them (Comparator declares
   * equals), and the proxy answers them itself.
   */
  private static boolean isObjectMethod(Method method) {
    final Class<?>[] params = method.getParameterTypes();
    return switch (method.getName()) {
      case "equals" -> params.length == 1 && params[0] == Object.class;
      case "hashCode", "toString" -> params.length == 0;
      default -> false;
    };
  }

  /** A Starlark result as the Java type {@code method} returns. */
  @Nullable
  static Object toJava(Object value, Method method) {
    final Class<?> type = method.getReturnType();
    if (type == void.class) {
      return null;
    }
    if (value == Starlark.NONE || value == null) {
      if (type.isPrimitive()) {
        throw new ClassCastException(method.getName() + " returned None, not " + type.getName());
      }
      return null;
    }
    if (value instanceof StarlarkInt i) {
      if (type == int.class || type == Integer.class) {
        return i.toBigInteger().intValueExact();
      }
      if (type == long.class || type == Long.class) {
        return i.toBigInteger().longValueExact();
      }
      if (type == BigInteger.class) {
        return i.toBigInteger();
      }
      if (type == short.class || type == Short.class) {
        return i.toBigInteger().shortValueExact();
      }
      if (type == byte.class || type == Byte.class) {
        return i.toBigInteger().byteValueExact();
      }
      if (type == double.class || type == Double.class) {
        return i.toBigInteger().doubleValue();
      }
      if (type == float.class || type == Float.class) {
        return i.toBigInteger().floatValue();
      }
    }
    if (value instanceof StarlarkFloat f) {
      if (type == double.class || type == Double.class) {
        return f.toDouble();
      }
      if (type == float.class || type == Float.class) {
        return (float) f.toDouble();
      }
    }
    if (type.isInstance(value) || (type == boolean.class && value instanceof Boolean)) {
      return value;
    }
    throw new ClassCastException(
        method.getName() + " returned " + Starlark.type(value) + ", not " + type.getName());
  }
}
