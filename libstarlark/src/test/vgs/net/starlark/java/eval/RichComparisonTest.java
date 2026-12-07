// Copyright 2026 Very Good Security Authors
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

import static com.google.common.truth.Truth.assertThat;
import static org.junit.Assert.assertThrows;

import com.google.common.collect.ImmutableMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.starlark.java.syntax.FileOptions;
import net.starlark.java.syntax.ParserInput;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/** Comparison operators on {@link RichComparable} values follow CPython's {@code do_richcompare}. */
@RunWith(JUnit4.class)
public final class RichComparisonTest {

  /** A value whose comparison methods return fixed answers; a null answer is NotImplemented. */
  private static class Value implements RichComparable {
    final String name;
    final Map<String, Boolean> answers;
    final List<String> calls;
    @Nullable final Value base;

    Value(String name, Map<String, Boolean> answers, List<String> calls, @Nullable Value base) {
      this.name = name;
      this.answers = answers;
      this.calls = calls;
      this.base = base;
    }

    @Override
    public boolean definesComparison(String method) {
      return answers.containsKey(method);
    }

    @Nullable
    @Override
    public Object callComparison(StarlarkThread thread, String method, Object other) {
      if (!answers.containsKey(method)) {
        return null;
      }
      calls.add(name + "." + method);
      return answers.get(method);
    }

    @Override
    public boolean isProperSubtypeOf(Object other) {
      return base != null && base == other;
    }

    @Override
    public String typeName() {
      return name;
    }
  }

  private final List<String> calls = new ArrayList<>();

  private Value value(String name, Map<String, Boolean> answers) {
    return new Value(name, answers, calls, null);
  }

  private static Object eval(String expr, Object a, Object b) throws Exception {
    Module module = Module.withPredeclared(StarlarkSemantics.DEFAULT, ImmutableMap.of("a", a, "b", b));
    try (Mutability mu = Mutability.create("test")) {
      StarlarkThread thread = StarlarkThread.createTransient(mu, StarlarkSemantics.DEFAULT);
      Starlark.execFile(
          ParserInput.fromString("r = " + expr, "test.star"), FileOptions.DEFAULT, module, thread);
      return module.getGlobal("r");
    }
  }

  @Test
  public void leftMethodFirstThenReflected() throws Exception {
    Value a = value("a", ImmutableMap.of("__lt__", false));
    Value b = value("b", ImmutableMap.of("__gt__", true));
    assertThat(eval("a < b", a, b)).isEqualTo(false);
    assertThat(eval("b > a", a, b)).isEqualTo(true);
    assertThat(calls).containsExactly("a.__lt__", "b.__gt__").inOrder();
  }

  @Test
  public void notImplementedAsksTheOtherOperand() throws Exception {
    Map<String, Boolean> notImplemented = new HashMap<>();
    notImplemented.put("__le__", null);
    Value a = new Value("a", notImplemented, calls, null);
    Value b = value("b", ImmutableMap.of("__ge__", true));
    assertThat(eval("a <= b", a, b)).isEqualTo(true);
    assertThat(calls).containsExactly("a.__le__", "b.__ge__").inOrder();
  }

  @Test
  public void subtypeOnTheRightGoesFirst() throws Exception {
    Value a = value("a", ImmutableMap.of("__eq__", true));
    Value b = new Value("b", ImmutableMap.of("__eq__", false), calls, a);
    assertThat(eval("a == b", a, b)).isEqualTo(false);
    assertThat(calls).containsExactly("b.__eq__");
  }

  @Test
  public void primitiveOperandReachesTheReflectedMethod() throws Exception {
    Value b = value("b", ImmutableMap.of("__gt__", true, "__eq__", true));
    assertThat(eval("1 < b", StarlarkInt.of(0), b)).isEqualTo(true);
    assertThat(eval("'s' == b", StarlarkInt.of(0), b)).isEqualTo(true);
    assertThat(calls).containsExactly("b.__gt__", "b.__eq__").inOrder();
  }

  @Test
  public void notEqualsFallsBackToEquals() throws Exception {
    Value a = value("a", ImmutableMap.of("__eq__", true));
    assertThat(eval("a != b", a, value("b", ImmutableMap.of()))).isEqualTo(false);
    assertThat(calls).containsExactly("a.__eq__");
  }

  @Test
  public void withoutMethodsEqualityIsIdentityAndOrderingFails() throws Exception {
    Value a = value("a", ImmutableMap.of());
    Value b = value("b", ImmutableMap.of());
    assertThat(eval("a == a", a, b)).isEqualTo(true);
    assertThat(eval("a == b", a, b)).isEqualTo(false);
    assertThat(eval("a != b", a, b)).isEqualTo(true);
    EvalException e = assertThrows(EvalException.class, () -> eval("a >= b", a, b));
    assertThat(e).hasMessageThat().isEqualTo("TypeError: '>=' not supported between instances of 'a' and 'b'");
    e = assertThrows(EvalException.class, () -> eval("a < 1", a, b));
    assertThat(e).hasMessageThat().isEqualTo("TypeError: '<' not supported between instances of 'a' and 'int'");
  }

  @Test
  public void sequencesCompareTheFirstUnequalElementsWithTheOperator() throws Exception {
    Value a = value("a", ImmutableMap.of("__lt__", false, "__le__", true));
    Value b = value("b", ImmutableMap.of());
    assertThat(eval("[a] < [b]", a, b)).isEqualTo(false); // neither is less: not an error
    assertThat(eval("(a,) <= (b,)", a, b)).isEqualTo(true);
    assertThat(eval("[a] < [a, b]", a, b)).isEqualTo(true); // equal prefix: by length
    assertThat(calls).containsExactly("a.__lt__", "a.__le__").inOrder();
    EvalException e = assertThrows(EvalException.class, () -> eval("[[a]] > [[b]]", a, b));
    assertThat(e).hasMessageThat().isEqualTo("TypeError: '>' not supported between instances of 'a' and 'b'");
    e = assertThrows(EvalException.class, () -> eval("[1] < ['s']", a, b));
    assertThat(e).hasMessageThat().isEqualTo("unsupported comparison: int <=> string");
  }

  @Test
  public void equalityWithNoneRunsNoMethod() throws Exception {
    Value a = value("a", ImmutableMap.of("__eq__", true, "__ne__", true));
    assertThat(eval("a == b", a, Starlark.NONE)).isEqualTo(false);
    assertThat(eval("b != a", a, Starlark.NONE)).isEqualTo(true);
    assertThat(calls).isEmpty();
  }

  /** A value outside RichComparison whose equals() accepts any {@link Value}. */
  private static final class EqualsAnyValue implements StarlarkValue {
    @Override
    public boolean equals(Object other) {
      return other instanceof Value;
    }

    @Override
    public int hashCode() {
      return 0;
    }
  }

  @Test
  public void anOtherOperandsEqualsAnswersWhenNoMethodDoes() throws Exception {
    Value a = value("a", ImmutableMap.of());
    EqualsAnyValue b = new EqualsAnyValue();
    assertThat(eval("a == b", a, b)).isEqualTo(true);
    assertThat(eval("b == a", a, b)).isEqualTo(true);
    assertThat(eval("b != a", a, b)).isEqualTo(false);
  }
}
