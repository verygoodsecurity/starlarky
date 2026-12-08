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
import net.starlark.java.syntax.TokenKind;

/**
 * Comparison operators on {@link RichComparable} values, in the order of CPython's {@code
 * do_richcompare}: the reflected method of a right operand whose type is a proper subtype of the
 * left one's, then the left operand's method, then the right operand's reflected method, skipping
 * any that is missing or returns {@code NotImplemented}. A missing {@code __ne__} answers {@code not
 * __eq__}. When no method answers, {@code ==} and {@code !=} fall back to {@link
 * RichComparable#equalsByDefault} and the ordering operators fail. Results are reduced to a bool,
 * as every Starlark comparison is. Unlike CPython, {@code ==} and {@code !=} with a {@code None}
 * operand test identity and run no method.
 *
 * <p>Lists and tuples are ordered as CPython orders them: by {@code op} on the first pair of
 * elements that are not {@code ==}, or by length when there is none. A three-way comparison cannot
 * express this when {@code __lt__} orders neither of two unequal elements first.
 */
public final class RichComparison {

  private RichComparison() {}

  /** Whether {@code x op y} is a comparison that {@link #compare} decides. */
  static boolean handles(TokenKind op, Object x, Object y) {
    return methodName(op) != null
        && (x instanceof RichComparable
            || y instanceof RichComparable
            || (isOrdering(op) && sameSequenceType(x, y)));
  }

  /** {@code x op y} for a comparison operator. */
  public static boolean compare(StarlarkThread thread, TokenKind op, Object x, Object y)
      throws EvalException {
    if (isOrdering(op) && sameSequenceType(x, y)) {
      return compareSequences(thread, op, (Sequence<?>) x, (Sequence<?>) y);
    }
    if ((x == Starlark.NONE || y == Starlark.NONE)
        && (op == TokenKind.EQUALS_EQUALS || op == TokenKind.NOT_EQUALS)) {
      // Starlark has no "is": "x == None" is how scripts test for None, so it runs no method.
      return (x == y) == (op == TokenKind.EQUALS_EQUALS);
    }
    String name = methodName(op);
    String reflected = methodName(reflection(op));
    RichComparable left = x instanceof RichComparable rx ? rx : null;
    RichComparable right = y instanceof RichComparable ry ? ry : null;

    boolean triedRight = false;
    if (right != null && right.isProperSubtypeOf(x)) {
      Object result = call(thread, right, reflected, x);
      if (result != null) {
        return Starlark.truth(result);
      }
      triedRight = true;
    }
    if (left != null) {
      Object result = call(thread, left, name, y);
      if (result != null) {
        return Starlark.truth(result);
      }
    }
    if (right != null && !triedRight) {
      Object result = call(thread, right, reflected, x);
      if (result != null) {
        return Starlark.truth(result);
      }
    }
    switch (op) {
      case EQUALS_EQUALS:
        return equalsByDefault(x, y);
      case NOT_EQUALS:
        return !equalsByDefault(x, y);
      default:
        throw Starlark.errorf(
            "TypeError: '%s' not supported between instances of '%s' and '%s'",
            op, typeName(x), typeName(y));
    }
  }

  /**
   * Equality as containers test it (list and dict lookups, {@code in}): identity first, as in
   * CPython, then {@code x == y}.
   */
  public static boolean equal(StarlarkThread thread, Object x, Object y) throws EvalException {
    return x == y || compare(thread, TokenKind.EQUALS_EQUALS, x, y);
  }

  /** Python's sort order ({@code list.sort} uses only {@code <}), as a {@code compareTo} result. */
  public static int sortOrder(StarlarkThread thread, Object x, Object y) throws EvalException {
    if (compare(thread, TokenKind.LESS, x, y)) {
      return -1;
    }
    return compare(thread, TokenKind.LESS, y, x) ? 1 : 0;
  }

  /** CPython's {@code list_richcompare} and {@code tuplerichcompare} for an ordering operator. */
  private static boolean compareSequences(
      StarlarkThread thread, TokenKind op, Sequence<?> x, Sequence<?> y) throws EvalException {
    int n = Math.min(x.size(), y.size());
    try {
      for (int i = 0; i < n; i++) {
        Object xelem = x.get(i);
        Object yelem = y.get(i);
        if (!equal(thread, xelem, yelem)) {
          return Starlark.truth(EvalUtils.binaryOp(op, xelem, yelem, thread));
        }
      }
    } catch (StackOverflowError unused) {
      throw Starlark.errorf(
          "cannot compare self-referential or overly nested data structures %s and %s",
          Starlark.reprForErrors(x), Starlark.reprForErrors(y));
    }
    int cmp = Integer.compare(x.size(), y.size());
    switch (op) {
      case LESS:
        return cmp < 0;
      case LESS_EQUALS:
        return cmp <= 0;
      case GREATER:
        return cmp > 0;
      default:
        return cmp >= 0;
    }
  }

  private static boolean isOrdering(TokenKind op) {
    return op != TokenKind.EQUALS_EQUALS && op != TokenKind.NOT_EQUALS;
  }

  private static boolean sameSequenceType(Object x, Object y) {
    return (x instanceof StarlarkList && y instanceof StarlarkList)
        || (x instanceof Tuple && y instanceof Tuple);
  }

  /** The value's method's result, or null if it has none or it returned NotImplemented. */
  @Nullable
  private static Object call(StarlarkThread thread, RichComparable value, String name, Object other)
      throws EvalException {
    if (name.equals("__ne__") && !value.definesComparison(name)) {
      // object.__ne__: the inverse of __eq__, unless __eq__ has no answer.
      Object equal = value.callComparison(thread, "__eq__", other);
      return equal == null ? null : !Starlark.truth(equal);
    }
    return value.callComparison(thread, name, other);
  }

  /**
   * Equality when no method answered. An operand that is not {@link RichComparable} answers with
   * its own {@code equals}, as its {@code __eq__} would (a multidict equals a mapping struct).
   */
  private static boolean equalsByDefault(Object x, Object y) {
    if (!(x instanceof RichComparable rx)) {
      return x.equals(y);
    }
    return rx.equalsByDefault(y) || (!(y instanceof RichComparable) && y.equals(x));
  }

  private static String typeName(Object x) {
    return x instanceof RichComparable rx ? rx.typeName() : Starlark.type(x);
  }

  @Nullable
  private static String methodName(TokenKind op) {
    switch (op) {
      case EQUALS_EQUALS:
        return "__eq__";
      case NOT_EQUALS:
        return "__ne__";
      case LESS:
        return "__lt__";
      case LESS_EQUALS:
        return "__le__";
      case GREATER:
        return "__gt__";
      case GREATER_EQUALS:
        return "__ge__";
      default:
        return null;
    }
  }

  /** The operator with its operands swapped: {@code x < y} is {@code y > x}. */
  private static TokenKind reflection(TokenKind op) {
    switch (op) {
      case LESS:
        return TokenKind.GREATER;
      case LESS_EQUALS:
        return TokenKind.GREATER_EQUALS;
      case GREATER:
        return TokenKind.LESS;
      case GREATER_EQUALS:
        return TokenKind.LESS_EQUALS;
      default:
        return op;
    }
  }
}
