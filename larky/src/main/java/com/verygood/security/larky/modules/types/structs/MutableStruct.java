package com.verygood.security.larky.modules.types.structs;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.Sets;
import com.verygood.security.larky.modules.types.Property;
import com.verygood.security.larky.modules.types.PyProtocols;
import com.verygood.security.larky.runtime.CurrentEvaluation;
import java.util.AbstractMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

import net.starlark.java.annot.StarlarkMethod;
import net.starlark.java.eval.Dict;
import net.starlark.java.eval.EvalException;
import net.starlark.java.eval.Mutability;
import net.starlark.java.eval.Starlark;
import net.starlark.java.eval.StarlarkCallable;
import net.starlark.java.eval.StarlarkEvalWrapper;
import net.starlark.java.eval.StarlarkFunction;
import net.starlark.java.eval.StarlarkThread;
import net.starlark.java.eval.StarlarkSemantics;
import net.starlark.java.eval.Tuple;

import org.jetbrains.annotations.Nullable;

class MutableStruct extends SimpleStruct {
  // The struct's own freeze state: the Mutability of the thread that created it. Not the thread.
  private final Mutability mutability;

  MutableStruct(Dict<String, Object> fields, Mutability mutability) {
    super(fields);
    this.mutability = mutability;
  }

  private MutableStruct(MethodFields fields, Mutability mutability) {
    super(fields);
    this.mutability = mutability;
    fields.receiver = this;
  }

  @Override
  @StarlarkMethod(name = PyProtocols.__DICT__, structField = true)
  public Dict<String, Object> dunderDict() throws EvalException {
    return composeAndFillDunderDictBuilder()
        .build(this.mutability);
  }

  @Override
  public Object getField(String name, @Nullable StarlarkThread thread) {
    Object field = super.getField(name, thread);
    /* if we have assigned a field that is a descriptor, we can invoke it */
    if (field == null
        || !Property.class.isAssignableFrom(field.getClass())) {
      return field;
    }
    final Property field1 = (Property) field;
    try {
      // on the caller's thread (the current evaluation's when the caller has none)
      return field1.get(thread);
    } catch (EvalException exception) {
      String s = String.format(
        "Exception encountered for property '%s' pointing to: '%s': %s",
        name, field, exception
      );
      throw new StarlarkEvalWrapper.Exc.RuntimeEvalException(s, exception, thread);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new StarlarkEvalWrapper.Exc.RuntimeEvalException(e, thread);
    }
  }

  @Override
  public void setField(String name, Object value) throws EvalException {
    setField(null, name, value);
  }

  /** {@code x.name = value}: {@code thread} is the interpreter's, or null for a caller that has none. */
  @Override
  public void setField(@Nullable StarlarkThread thread, String name, Object value) throws EvalException {
    if (this.mutability.isFrozen()) {
      throw new EvalException("Attempting to update a frozen structure");
    }
    Object field = this.fields.get(name);
    /* if we have assigned a field that is a descriptor, we can invoke it */
    if (field == null
          || !Property.class.isAssignableFrom(field.getClass())
          || Property.class.isAssignableFrom(value.getClass())) {
      Dict<String, Object> instanceFields = fields instanceof MethodFields wrapped
          ? wrapped.instanceFields : (Dict<String, Object>) fields;
      instanceFields.putEntry(name, value);
      return;
    }

    try {
      ((Property) field).set(value, name, thread != null ? thread : CurrentEvaluation.requireThread());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new EvalException(e);
    }
  }

  @Override
  public String toString() {
    String result;
    if (this.fields.containsKey("data")) {
      result = this.fields.get("data").toString();
    } else {
      Object dict = fields instanceof MethodFields ? Dict.immutableCopyOf(fields) : fields;
      result = Starlark.repr(dict, StarlarkSemantics.DEFAULT);
    }
    return result;
  }

  /** Shares method definitions across instances. Instance fields can shadow a method. */
  record Factory(Dict<String, StarlarkFunction> methods) implements StarlarkCallable {
    @Override
    public String getName() {
      return "mutablestruct_factory";
    }

    @Override
    public Object call(StarlarkThread thread, Tuple args, Dict<String, Object> kwargs)
        throws EvalException {
      if (!args.isEmpty()) {
        throw Starlark.errorf("mutablestruct factory accepts keyword arguments only");
      }
      return new MutableStruct(new MethodFields(kwargs, methods), thread.mutability());
    }
  }

  private static final class MethodFields extends AbstractMap<String, Object> {
    private final Dict<String, Object> instanceFields;
    private final Dict<String, StarlarkFunction> methods;
    private MutableStruct receiver;
    private Map<StarlarkFunction, StarlarkFunction> bound;

    MethodFields(Dict<String, Object> instanceFields, Dict<String, StarlarkFunction> methods) {
      this.instanceFields = instanceFields;
      this.methods = methods;
    }

    @Override
    public Object get(Object name) {
      Object field = instanceFields.get(name);
      if (field != null) {
        return field;
      }
      StarlarkFunction method = methods.get(name);
      return method == null ? null : bind(method);
    }

    // A frozen struct can be read by more than one evaluation. Bind without executing a method
    // or capturing the reader's thread. Aliases for the same method have the same bound value.
    private synchronized StarlarkFunction bind(StarlarkFunction method) {
      if (bound == null) {
        bound = new IdentityHashMap<>();
      }
      return bound.computeIfAbsent(method, key -> key.withClosureBinding("self", receiver));
    }

    @Override
    public boolean containsKey(Object name) {
      return instanceFields.containsKey(name) || methods.containsKey(name);
    }

    @Override
    public Set<String> keySet() {
      return Sets.union(instanceFields.keySet(), methods.keySet());
    }

    @Override
    public Set<Entry<String, Object>> entrySet() {
      ImmutableMap.Builder<String, Object> entries = ImmutableMap.builder();
      for (String name : keySet()) {
        entries.put(name, get(name));
      }
      return entries.buildOrThrow().entrySet();
    }
  }

}
