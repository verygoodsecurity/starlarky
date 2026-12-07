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
import java.util.Map;
import javax.annotation.Nullable;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/** Tests that a {@link DictLike} value is its {@link DictLike#asDict} where a dict is expected. */
@RunWith(JUnit4.class)
public final class DictLikeTest {

  /** Stands in for {"a": 1, "b": 2}, or for no dict if {@code dict} is null. */
  private record Stub(@Nullable Map<?, ?> dict) implements DictLike, StarlarkIterable<Object> {
    @Override
    public Map<?, ?> asDict() {
      return dict == null ? null : Dict.immutableCopyOf(dict);
    }

    @Override
    public java.util.Iterator<Object> iterator() {
      return java.util.List.<Object>of("a", "b").iterator();
    }
  }

  private final EvaluationTestCase ev = new EvaluationTestCase();

  private EvaluationTestCase withStubs() throws Exception {
    return ev.update("x", new Stub(ImmutableMap.of("a", StarlarkInt.of(1), "b", StarlarkInt.of(2))))
        .update("none", new Stub(null));
  }

  @Test
  public void dictAndUpdateTakeItsDict() throws Exception {
    withStubs();
    assertThat(ev.eval("dict(x) == {'a': 1, 'b': 2}")).isEqualTo(true);
    assertThat(ev.eval("type(dict(x))")).isEqualTo("dict");
    ev.exec("d = {'c': 3}", "d.update(x)");
    assertThat(ev.eval("d")).isEqualTo(Dict.immutableCopyOf(
        ImmutableMap.of("c", StarlarkInt.of(3), "a", StarlarkInt.of(1), "b", StarlarkInt.of(2))));
  }

  @Test
  public void aDictEqualsItsDictAlsoInsideContainers() throws Exception {
    withStubs();
    assertThat(ev.eval("{'a': 1, 'b': 2} == x")).isEqualTo(true);
    assertThat(ev.eval("{'a': 1} != x")).isEqualTo(true);
    assertThat(ev.eval("{} == x")).isEqualTo(false);
    assertThat(ev.eval("[{'a': 1, 'b': 2}] == [x]")).isEqualTo(true);
    assertThat(ev.eval("({'a': 1, 'b': 2},) == (x,)")).isEqualTo(true);
    assertThat(ev.eval("{'k': {'a': 1, 'b': 2}} == {'k': x}")).isEqualTo(true);
    // the stub's own equals is identity: x == d is up to the DictLike
    assertThat(ev.eval("x == {'a': 1, 'b': 2}")).isEqualTo(false);
  }

  @Test
  public void aFrozenDictOfAnySizeEqualsItsDict() throws Exception {
    for (int size : new int[] {0, 1, 2, 3, 9}) {
      java.util.LinkedHashMap<String, Object> contents = new java.util.LinkedHashMap<>();
      for (int i = 0; i < size; i++) {
        contents.put("k" + i, StarlarkInt.of(i));
      }
      ev.update("x", new Stub(contents)).update("frozen", Dict.immutableCopyOf(contents));
      assertThat(ev.eval("frozen == x")).isEqualTo(true);
      assertThat(ev.eval("[frozen] == [x]")).isEqualTo(true);
      assertThat(ev.eval("frozen != x")).isEqualTo(false);
    }
  }

  @Test
  public void unionTakesItsDict() throws Exception {
    withStubs();
    assertThat(ev.eval("x | {'b': 9, 'c': 3} == {'a': 1, 'b': 9, 'c': 3}")).isEqualTo(true);
    assertThat(ev.eval("{'b': 9, 'c': 3} | x == {'b': 2, 'c': 3, 'a': 1}")).isEqualTo(true);
    assertThat(ev.eval("type(x | {})")).isEqualTo("dict");
  }

  @Test
  public void inPlaceUnionUpdatesTheDict() throws Exception {
    withStubs();
    ev.exec(
        "def f():",
        "  a = {'c': 3}",
        "  b = a",
        "  a |= x",
        "  return b == {'c': 3, 'a': 1, 'b': 2} and a == b",
        "def g(frozen):",
        "  frozen |= x");
    assertThat(ev.eval("f()")).isEqualTo(true);
    // a frozen dict still refuses it
    ev.update("frozen", Dict.immutableCopyOf(ImmutableMap.of("c", StarlarkInt.of(3))));
    EvalException e = assertThrows(EvalException.class, () -> ev.eval("g(frozen)"));
    assertThat(e).hasMessageThat().contains("trying to mutate a frozen dict value");
  }

  @Test
  public void withoutADictItIsNotADict() throws Exception {
    withStubs();
    assertThat(ev.eval("{'a': 1, 'b': 2} == none")).isEqualTo(false);
    EvalException e = assertThrows(EvalException.class, () -> ev.eval("dict(none)"));
    assertThat(e).hasMessageThat().contains("dictionary update sequence element #0 is not iterable");
    e = assertThrows(EvalException.class, () -> ev.eval("none | {}"));
    assertThat(e).hasMessageThat().contains("unsupported binary operation");
  }
}
