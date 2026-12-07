package com.verygood.security.larky.objects;

import com.verygood.security.larky.runtime.CurrentEvaluation;
import com.verygood.security.larky.objects.type.LarkyClassType;
import net.starlark.java.syntax.StarlarkType;
import com.google.common.collect.ImmutableCollection;
import com.google.common.collect.ImmutableSortedSet;
import com.google.common.collect.Maps;
import java.util.Map;

import com.verygood.security.larky.modules.types.LarkyCollection;
import com.verygood.security.larky.modules.types.PyProtocols;
import com.verygood.security.larky.modules.types.RichComparisons;
import com.verygood.security.larky.modules.types.structs.StructBinOp;
import com.verygood.security.larky.objects.type.LarkyType;
import com.verygood.security.larky.parser.StarlarkUtil;

import net.starlark.java.annot.Param;
import net.starlark.java.annot.ParamType;
import net.starlark.java.annot.StarlarkMethod;
import net.starlark.java.eval.Dict;
import net.starlark.java.eval.EvalException;
import net.starlark.java.eval.HasBinary;
import net.starlark.java.eval.Printer;
import net.starlark.java.eval.RichComparable;
import net.starlark.java.eval.Starlark;
import net.starlark.java.eval.StarlarkThread;
import net.starlark.java.eval.Tuple;
import net.starlark.java.eval.StarlarkCallable;
import net.starlark.java.eval.StarlarkSemantics;
import net.starlark.java.syntax.TokenKind;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;


public class LarkyPyObject implements
  PyObject,
    Comparable<LarkyPyObject>,
    LarkyCollection,
    HasBinary,
    RichComparable
{

  private final LarkyType.Origin origin;
  private final LarkyType __class__;
  private final Dict<String, Object> __dict__;

  // just a simple default to avoid re-allocation as the initial
  // capacity size defaults to 1 which is just too small
  private static final int INITIAL_DICT_CAPACITY = 5;
  private static final Map<String, Object> INITIAL_DICT =
    Maps.newLinkedHashMapWithExpectedSize(INITIAL_DICT_CAPACITY);

  public LarkyPyObject(LarkyType klass, StarlarkThread instanceThread) {
    this.origin = LarkyType.Origin.LARKY;
    this.__dict__ = Dict.copyOf(instanceThread.mutability(), INITIAL_DICT);
    this.__class__ = klass;
  }

  @Override
  public void __init__(Tuple args, Dict<String, ?> keywords) throws EvalException {
    StarlarkThread thread = CurrentEvaluation.requireThread();
    Object init = this.getField("__init__", thread);
    if (init != null && StarlarkUtil.isCallable(init)) {
      try {
        Starlark.call(
          thread,
          StarlarkUtil.toCallable(init),
          args,
          Dict.cast(keywords, String.class, Object.class, this + ".__init__()")
        );
      } catch (InterruptedException e) {
        throw new EvalException(e);
      }
    }
  }

  @Override
  public LarkyType.Origin getOrigin() {
    return this.origin;
  }


  @Override
  public String typeName() {
    return typeClass().__name__();
  }

  @Override
  public LarkyType typeClass() {
    return this.__class__;
  }

  @Override
  public StarlarkType getStarlarkType(StarlarkSemantics semantics) {
    return LarkyClassType.of(this.__class__, this instanceof StarlarkCallable);
  }

  @Override
  public LarkyType __class__() {
    return this.__class__;
  }

  @Override
  public PyObject __new__(Tuple args, Dict<String, Object> kwargs, StarlarkThread thread) {
    throw new UnsupportedOperationException(); // TODO: implement me
  }

  @Override
  public void debugPrint(Printer p, StarlarkThread thread) {
    // This repr function prints only the fields.
    // Any methods are still accessible through dir/getattr/hasattr.
    p.append(typeName()).append("(");
    String sep = "";
    for (Map.Entry<String, Object> e : __dict__.entrySet()) {
      p.append(sep).append(e.getKey()).append(" = ").repr(e.getValue(), thread.getSemantics());
      sep = ", ";
    }
    p.append(")");
  }

  @Override
  public String toString() {
    return __repr__();
  }

  @Override
  public void repr(Printer printer, StarlarkSemantics semantics) {
    printer.append(this.__repr__());
  }

  @Override
  public void str(Printer printer, StarlarkSemantics semantics) {
    printer.append(this.__str__());
  }

  @Override
  public String __str__() {
    return this.__repr__();
  }

  @Override
  public String __repr__() {
    return String.format("<'%s' object>",
      typeName()
    );
  }

  @Override
  public StarlarkThread getCurrentThread() {
    return CurrentEvaluation.currentOrNull();
  }

  @Override
  public Dict<?, ?> __dict__() {
    return this.__dict__;
  }

  @Override
  public Map<String, Object> getInternalDictUnsafe() {
    return this.__dict__;
  }

  @Override
  public <K, V> void setItemUnsafe(K key, V value) throws EvalException {
    this.__dict__.putEntry((String) key, value);
  }

  /** Sort order, from {@code <} as Python sorts. */
  @Override
  public int compareTo(@NotNull LarkyPyObject o) {
    return RichComparisons.compareTo(this, o);
  }

  /** Identity, then {@code ==}: see {@link RichComparisons#equals}. */
  @Override
  public boolean equals(Object obj) {
    return RichComparisons.equals(this, obj);
  }

  /**
   * Whether the object or its type has the special method {@code name}. Found without a thread
   * ({@link #getField} binds methods, which needs one) and, as in Python's special method lookup,
   * without {@code __getattr__}.
   */
  @Override
  public boolean definesComparison(String name) {
    return typeClass().lookup(name) != null || getInternalDictUnsafe().containsKey(name);
  }

  @Nullable
  @Override
  public Object callComparison(StarlarkThread thread, String name, Object other) throws EvalException {
    return definesComparison(name) ? RichComparisons.call(this, thread, name, other) : null;
  }

  @Override
  public boolean isProperSubtypeOf(Object other) {
    return other instanceof LarkyPyObject o
        && typeClass() != o.typeClass()
        && typeClass().isSubtypeOf(o.typeClass());
  }

  /**
   * Hashable as in Python, mutable or not: by the type's {@code __hash__}; by {@link #hashByDefault}
   * when no class in its MRO defines {@code __hash__} or {@code __eq__}; not at all when {@code
   * __hash__} is None, set so or because a class defines {@code __eq__} without {@code __hash__}.
   */
  @Override
  public void checkHashable() throws EvalException {
    Object method = hashMethod();
    if (method == Starlark.NONE) {
      throw Starlark.errorf("unhashable type: '%s'", typeName());
    }
    if (method != null) {
      // Report a failing or ill-typed __hash__ here, as an EvalException, rather than from
      // hashCode(), which the dict calls next and which can only throw unchecked exceptions.
      callHash(method, CurrentEvaluation.requireThread());
    }
  }

  @Override
  public final int hashCode() {
    Object method = hashMethod();
    if (method == null || method == Starlark.NONE) {
      return hashByDefault();
    }
    StarlarkThread thread = CurrentEvaluation.requireThread();
    try {
      return callHash(method, thread);
    } catch (EvalException e) {
      throw StructBinOp.uncheckedEvalError(e, thread);
    }
  }

  /** The hash when the type has no {@code __hash__}, consistent with {@link #equalsByDefault}. */
  protected int hashByDefault() {
    return System.identityHashCode(this);
  }

  /**
   * The {@code __hash__} found along the MRO, as Python sets it: a class that defines {@code __eq__}
   * but not {@code __hash__} has {@code __hash__ = None}. Null when no class defines either.
   */
  @Nullable
  private Object hashMethod() {
    for (Object base : typeClass().getMRO()) {
      Map<String, Object> dict = ((PyObject) base).getInternalDictUnsafe();
      Object method = dict.get(PyProtocols.__HASH__);
      if (method != null) {
        return method;
      }
      if (dict.containsKey(PyProtocols.__EQ__)) {
        return Starlark.NONE;
      }
    }
    return null;
  }

  private int callHash(Object method, StarlarkThread thread) throws EvalException {
    return RichComparisons.hashOf(invoke(thread, method, Tuple.of(this), Dict.empty()));
  }

  @Override
  public ImmutableCollection<String> getFieldNames() {
    return ImmutableSortedSet.copyOf(this.__dict__.keySet());
  }

  @Override
  @StarlarkMethod(
    name = "__getattribute__",
    doc = " <pre>__getattribute__</pre> provides attribute read access on the object and its type.                              " +
            "\n" +
            "The default instance {@code __getattribute__} slot implements dictionary look-up on the type and the instance. It" +
            "is the starting point for activating the descriptor protocol. The following order of precedence applies when     " +
            "looking for the value of an attribute:                                                                           " +
            "<ol>                                                                                                             " +
            "<li>a data descriptor from the dictionary of the type</li>                                                       " +
            "<li>a value in the instance dictionary of {@code obj}</li>                                                       " +
            "<li>a non-data descriptor from dictionary of the type</li>                                                       " +
            "<li>a value from the dictionary of the type</li>                                                                 " +
            "</ol>                                                                                                            " +
            "If a matching entry on the type is a data descriptor (case 1),                                                   " +
            "but throws AttributeError, the instance dictionary (if                                                           " +
            "any) will be consulted, and the subsequent cases (3 and 4)                                                       " +
            "skipped. A non-data descriptor that throws an                                                                    " +
            "AttributeError (case 3) causes case 4 to be skipped.                                                             ",
    parameters = {
      @Param(name = "name", allowedTypes = {@ParamType(type = String.class)})
    },
    useStarlarkThread = true
  )
  public final Object __getattribute__(String name, StarlarkThread thread)
    throws EvalException {
    return GetAttribute.get(this, name, thread);
  }

  /**
   * As {@link PyObject#getField}, which calls {@link #__getattribute__} and falls back to
   * {@code __getattr__} if it throws, but without creating an AttributeError for a missing
   * attribute: attribute probes (e.g. for {@code __iter__} or {@code __contains__}) are frequent.
   */
  @Nullable
  @Override
  public Object getField(String name, @Nullable StarlarkThread thread) {
    Object value;
    try {
      value = GetAttribute.find(this, name, thread);
    } catch (EvalException ex) {
      value = null;
    }
    return value != null ? value : GetAttribute.dunderGetAttr(this, name, thread, /*throwExc=*/false);
  }

  @Override
  public void __setattr__(String name, Object value, StarlarkThread thread) throws EvalException {
    SetAttribute.set(this, name, value, thread);
  }

  @Override
  public void __delattr__(String name, StarlarkThread thread) throws EvalException {
    DeleteAttribute.delete(this, name, thread);
  }

  @Nullable
  @Override
  public Object binaryOp(TokenKind op, Object that, boolean thisLeft) throws EvalException {
    // important to note this: https://docs.python.org/3/reference/datamodel.html#special-method-lookup
    // special methods automatically delegate to the underlying type
    // we should bypass the instance dictionary if it's a SpecialMethod
    return this.typeClass().binaryOp(op, that, thisLeft);
  }


}
