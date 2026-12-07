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

import java.util.Collection;
import java.util.Map;
import javax.annotation.Nullable;

/**
 * Dict and set lookups that hash the key once, as CPython's do. Java's hash maps skip the hash
 * while they have no table, so an empty dict or set would otherwise never run a key's {@code
 * __hash__}, nor raise its error.
 */
final class PythonLookups {

  private PythonLookups() {}

  /** {@code map.get(key)}, with the key hashed even when the map is empty. */
  @Nullable
  static <V> V get(Map<?, V> map, Object key) {
    if (map.isEmpty()) {
      key.hashCode();
      return null;
    }
    return map.get(key);
  }

  /** {@code map.containsKey(key)}, with the key hashed even when the map is empty. */
  static boolean containsKey(Map<?, ?> map, Object key) {
    if (map.isEmpty()) {
      key.hashCode();
      return false;
    }
    return map.containsKey(key);
  }

  /** {@code set.contains(element)}, with the element hashed even when the set is empty. */
  static boolean contains(Collection<?> set, Object element) {
    if (set.isEmpty()) {
      element.hashCode();
      return false;
    }
    return set.contains(element);
  }
}
