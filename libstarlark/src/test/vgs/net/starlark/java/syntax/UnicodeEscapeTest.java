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
package net.starlark.java.syntax;

import static com.google.common.truth.Truth.assertWithMessage;

import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/** Tests the {@code \\u} and {@code \\U} escapes in string and bytes literals. */
@RunWith(JUnit4.class)
public final class UnicodeEscapeTest {

  private static List<String> errors(String src) {
    return StarlarkFile.parse(ParserInput.fromString(src, "a.star")).errors().stream()
        .map(SyntaxError::message)
        .toList();
  }

  private static void assertRejected(String src, String codePoint) {
    assertWithMessage("errors(%s)", src)
        .that(errors(src))
        .containsExactly("invalid Unicode code point U+" + codePoint);
  }

  private static void assertAccepted(String src) {
    assertWithMessage("errors(%s)", src).that(errors(src)).isEmpty();
  }

  @Test
  public void everySurrogateIsRejected() {
    for (String prefix : new String[] {"", "b"}) {
      assertRejected(prefix + "'\\ud800'", "D800");
      assertRejected(prefix + "'\\udbff'", "DBFF");
      assertRejected(prefix + "'\\udc00'", "DC00");
      assertRejected(prefix + "'\\udfff'", "DFFF");
      assertRejected(prefix + "'\\U0000dfff'", "DFFF");
    }
  }

  @Test
  public void codePointsAroundTheSurrogatesAreAccepted() {
    for (String prefix : new String[] {"", "b"}) {
      assertAccepted(prefix + "'\\ud7ff'");
      assertAccepted(prefix + "'\\ue000'");
      assertAccepted(prefix + "'\\U0000e000'");
    }
  }
}
