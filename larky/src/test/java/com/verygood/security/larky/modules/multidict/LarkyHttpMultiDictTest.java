/*
 * Copyright 2026 Very Good Security Authors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.verygood.security.larky.modules.multidict;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import com.google.common.base.Throwables;
import com.verygood.security.larky.LarkySemantics;
import com.verygood.security.larky.jsr223.LarkyScriptEngine;
import com.verygood.security.larky.parser.ParsedStarFile;
import com.verygood.security.larky.runtime.CurrentEvaluation;
import net.starlark.java.eval.Module;
import net.starlark.java.eval.Mutability;
import net.starlark.java.eval.StarlarkThread;
import net.starlark.java.lib.StarlarkEncodable;
import org.junit.Test;

/** HTTP headers are a LarkyHttpMultiDict; every other multidict is a plain LarkyMultiDict. */
public class LarkyHttpMultiDictTest {

  private static Module globals(String script) throws Exception {
    return ((ParsedStarFile) new LarkyScriptEngine().eval(script)).getModule();
  }

  @Test
  public void headersAreHttpMultidictsWhereverTheyAreMade() throws Exception {
    Module module = globals("""
        load("@vgs//http/headers", "VGSCIMultiDict")
        load("@vgs//http/request", "VGSHttpRequest")
        load("@vgs//http/response", "VGSHttpResponse")
        built = VGSCIMultiDict([("Set-Cookie", "a=1"), ("set-cookie", "b=2")])
        copied = built.copy()
        request = VGSHttpRequest("http://example.com/p", data=b"", headers={"X-A": "1"}, method="POST").headers
        response = VGSHttpResponse(b"x", headers={"X-A": "1"}, status_code=200).headers
        r = VGSHttpRequest("http://example.com/p", data=b"", headers={}, method="POST")
        r.headers = {"X-B": "2"}
        assigned_request = r.headers
        s = VGSHttpResponse(b"x", headers={}, status_code=200)
        s.headers = {"X-B": "2"}
        assigned_response = s.headers
        """);

    for (String name :
        new String[] {"built", "copied", "request", "response", "assigned_request", "assigned_response"}) {
      Object headers = module.getGlobal(name);
      assertSame(name, LarkyHttpMultiDict.class, headers.getClass());
      assertTrue(name, headers instanceof StarlarkEncodable);
    }
    LarkyMultiDict copied = (LarkyMultiDict) module.getGlobal("copied");
    assertEquals(2, copied.size());
  }

  @Test
  public void otherMultidictsAndProxiesArePlain() throws Exception {
    Module module = globals("""
        load("@vendor//multidict", "MultiDict", "CIMultiDict", "CIMultiDictProxy")
        load("@vgs//http/headers", "VGSCIMultiDict")
        plain = MultiDict([("a", "1")])
        ci = CIMultiDict([("a", "1")])
        proxy = CIMultiDictProxy(VGSCIMultiDict([("X-A", "1"), ("x-a", "2")]))
        proxy_value = proxy["X-A"]
        """);

    for (String name : new String[] {"plain", "ci", "proxy"}) {
      Object md = module.getGlobal(name);
      assertSame(name, LarkyMultiDict.class, md.getClass());
      assertFalse(name, md instanceof StarlarkEncodable);
    }
    // a proxy of headers is a plain multidict view: a name reads as its first line
    assertEquals("1", module.getGlobal("proxy_value"));
  }

  @Test
  public void popRemovesNothingWhenTheFieldValueCannotBeMade() throws Exception {
    var engine = new LarkyScriptEngine();
    var file = engine.eval("""
        load("@stdlib//larky", "larky")
        load("@vgs//http/headers", "VGSCIMultiDict")
        def _fails():
            fail("no str")
        def build():
            return VGSCIMultiDict([("X-A", "1"), ("x-a", larky.mutablestruct(__str__ = _fails))])
        def pop(headers):
            return headers.pop("X-A")
        """);
    try (var mutability = Mutability.create("pop")) {
      var thread = StarlarkThread.createTransient(mutability, LarkySemantics.LARKY_SEMANTICS);
      try (var scope = CurrentEvaluation.enter(thread)) {
        var headers = (LarkyMultiDict) engine.invokeMethodInScope(thread, file, "build");
        var failure = assertThrows(Exception.class, () -> engine.invokeMethodInScope(thread, file, "pop", headers));
        assertTrue(Throwables.getStackTraceAsString(failure), Throwables.getStackTraceAsString(failure).contains("no str"));
        // the field value is made before any line is removed
        assertEquals(2, headers.size());
      }
    }
  }
}
