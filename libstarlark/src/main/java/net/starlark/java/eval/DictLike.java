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

import java.util.Map;
import javax.annotation.Nullable;

/**
 * A Starlark value that stands in for a dict it replaced, such as a header multidict that used to
 * be a plain dict. Where a dict is expected, {@code dict(x)}, {@code d.update(x)}, {@code d == x}
 * (a dict's {@code equals}, also inside lists, tuples and dicts), {@code x | d}, {@code d | x} and
 * {@code d |= x} use {@link #asDict} in its place, and {@code x |= d} is {@link #updateInPlace}. {@code x == d} is {@code x}'s own {@code equals},
 * which should agree.
 */
public interface DictLike extends StarlarkValue {

  /**
   * A new map of this value's contents as the dict it replaced, or {@code null} if this value is not
   * a stand-in for a dict.
   */
  @Nullable
  Map<?, ?> asDict();

  /**
   * {@code x |= other} with this value on the left: updates this value in place, as {@code
   * dict.update} updates a dict, and returns true; or returns false if this value has no in-place
   * update, and {@code |=} then makes a new dict.
   */
  default boolean updateInPlace(Object other, StarlarkThread thread) throws EvalException {
    return false;
  }

  /** {@code x}'s {@link #asDict} if it has one, otherwise {@code x}. */
  static Object orDict(Object x) {
    if (x instanceof DictLike like) {
      Map<?, ?> dict = like.asDict();
      if (dict != null) {
        return dict;
      }
    }
    return x;
  }
}
