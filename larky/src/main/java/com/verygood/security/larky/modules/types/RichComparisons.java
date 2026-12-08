// Copyright 2026 Very Good Security Authors. All rights reserved.
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//    http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.

package com.verygood.security.larky.modules.types;

import com.verygood.security.larky.modules.globals.LarkyGlobals;
import com.verygood.security.larky.modules.types.structs.StructBinOp;
import com.verygood.security.larky.runtime.CurrentEvaluation;

import net.starlark.java.eval.Dict;
import net.starlark.java.eval.EvalException;
import net.starlark.java.eval.RichComparable;
import net.starlark.java.eval.RichComparison;
import net.starlark.java.eval.Starlark;
import net.starlark.java.eval.StarlarkInt;
import net.starlark.java.eval.StarlarkThread;
import net.starlark.java.eval.Tuple;

import org.jetbrains.annotations.Nullable;

/**
 * The comparison special methods of Larky objects (class instances and structs), which {@link
 * RichComparison} runs, and the Java {@code equals}/{@code compareTo}/{@code hashCode} built on
 * them.
 */
public final class RichComparisons {

  private RichComparisons() {}

  /**
   * Calls {@code self}'s special method {@code name} with {@code other}, for {@link
   * RichComparable#callComparison}: its result, or null if it returned {@code NotImplemented}. The
   * caller has checked that {@code self} defines the method.
   */
  @Nullable
  public static Object call(LarkyObject self, StarlarkThread thread, String name, Object other)
      throws EvalException {
    Object method = self.getField(name, thread);
    if (method == null) {
      return null;
    }
    Object result = self.invoke(thread, method, Tuple.of(other), Dict.empty());
    return LarkyGlobals.isSentinel(result) ? null : result;
  }

  /**
   * Java equality, as list and dict lookups use it: identity, then {@code ==}. An error raised by
   * {@code __eq__} propagates as an unchecked evaluation error, since {@code equals} cannot throw
   * {@link EvalException}. Without an evaluation, values that define no {@code __eq__} still compare
   * by default; running an {@code __eq__} fails closed, as other struct callbacks do.
   */
  public static boolean equals(RichComparable self, @Nullable Object other) {
    if (self == other) {
      return true;
    }
    if (other == null) {
      return false;
    }
    StarlarkThread thread = CurrentEvaluation.currentOrNull();
    if (thread == null) {
      if (!self.definesComparison("__eq__")
          && !(other instanceof RichComparable o && o.definesComparison("__eq__"))) {
        return self.equalsByDefault(other);
      }
      thread = CurrentEvaluation.requireThread();
    }
    try {
      return RichComparison.equal(thread, self, other);
    } catch (EvalException e) {
      throw StructBinOp.uncheckedEvalError(e, thread);
    }
  }

  /**
   * The hash code of a {@code __hash__} result, an int or a bool (an int in Python): that of the
   * value, so {@code hash(x) == hash(x.__hash__())} as in Python.
   */
  public static int hashOf(Object result) throws EvalException {
    if (result instanceof StarlarkInt || result instanceof Boolean) {
      return result.hashCode();
    }
    throw Starlark.errorf("TypeError: __hash__ method should return an integer");
  }

  /** Sort order ({@code sorted}, {@code min}, {@code max}), from {@code <} as Python sorts. */
  public static int compareTo(RichComparable self, Object other) {
    StarlarkThread thread = CurrentEvaluation.requireThread();
    try {
      return RichComparison.sortOrder(thread, self, other);
    } catch (EvalException e) {
      throw StructBinOp.uncheckedEvalError(e, thread);
    }
  }
}
