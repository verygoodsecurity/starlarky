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

package com.verygood.security.larky.modules.crypto.Hash;

import com.verygood.security.larky.objects.LarkyNativeClass;
import com.verygood.security.larky.objects.LarkyNativeObject;
import net.starlark.java.annot.StarlarkBuiltin;
import net.starlark.java.eval.Mutability;
import net.starlark.java.eval.Printer;
import net.starlark.java.eval.Starlark;
import net.starlark.java.eval.StarlarkInt;
import net.starlark.java.eval.StarlarkSemantics;

/**
 * One of the stock Crypto.Hash modules (MD5, SHA1, SHA224, SHA256, SHA384, SHA512), as scripts
 * see it: {@code digest_size}, {@code block_size}, {@code new} and {@code _pbkdf2_hmac_assist},
 * with the algorithm's name as its {@code __name__} and {@code type()}. Java code that receives a
 * digestmod computes the hash itself when it is one of these, and calls any other digestmod as a
 * Starlark object.
 */
@StarlarkBuiltin(name = "hash_module", documented = false)
public final class StockHashModule extends LarkyNativeObject {

  static final LarkyNativeClass<StockHashModule> CLASS =
      LarkyNativeClass.named("hash_module", StockHashModule.class)
          .property("digest_size", (self, thread) -> StarlarkInt.of(self.hash.digestSize()))
          .property("block_size", (self, thread) -> StarlarkInt.of(self.hash.blockSize()))
          .property("new", (self, thread) -> self.newFunction)
          .property("_pbkdf2_hmac_assist", (self, thread) -> self.pbkdf2HmacAssist)
          .build();

  private final StockHash hash;
  // the module's new() and _pbkdf2_hmac_assist(), written in Starlark
  private final Object newFunction;
  private final Object pbkdf2HmacAssist;

  public StockHashModule(StockHash hash, Object newFunction, Object pbkdf2HmacAssist, Mutability mutability) {
    super(CLASS, Starlark.NONE, mutability);
    this.hash = hash;
    this.newFunction = newFunction;
    this.pbkdf2HmacAssist = pbkdf2HmacAssist;
  }

  /** The algorithm of this module. */
  public StockHash hash() {
    return hash;
  }

  @Override
  public String typeName() {
    return hash.name();
  }

  @Override
  public void repr(Printer printer, StarlarkSemantics semantics) {
    printer.append("<class '").append(hash.name()).append("'>");
  }
}
