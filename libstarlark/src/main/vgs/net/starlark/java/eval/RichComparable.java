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

package net.starlark.java.eval;

import javax.annotation.Nullable;

/**
 * A value whose comparison operators ({@code == != < <= > >=}) run Python's special methods
 * ({@code __eq__}, {@code __ne__}, {@code __lt__}, {@code __le__}, {@code __gt__}, {@code __ge__}).
 * {@link RichComparison} decides which method runs, in CPython's order.
 */
public interface RichComparable extends StarlarkValue {

  /** Whether this value has the special method {@code name} (e.g. {@code "__ne__"}). */
  boolean definesComparison(String name);

  /**
   * Calls this value's special method {@code name} with {@code other}. Returns its result, or null
   * if this value has no such method or the method returned {@code NotImplemented}.
   */
  @Nullable
  Object callComparison(StarlarkThread thread, String name, Object other) throws EvalException;

  /**
   * Whether this value's type is a proper subtype of {@code other}'s type, which gives this value's
   * reflected method priority when it is the right operand.
   */
  boolean isProperSubtypeOf(Object other);

  /** Equality when no {@code __eq__} or {@code __ne__} decides it: identity, by default. */
  default boolean equalsByDefault(Object other) {
    return this == other;
  }

  /** The type name used in comparison errors. */
  String typeName();
}
