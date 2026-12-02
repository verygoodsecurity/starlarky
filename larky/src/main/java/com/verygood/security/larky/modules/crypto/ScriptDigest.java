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

package com.verygood.security.larky.modules.crypto;

import com.google.common.collect.ImmutableMap;
import com.verygood.security.larky.runtime.CurrentEvaluation;

import net.starlark.java.eval.EvalException;
import net.starlark.java.eval.IntLimits;
import net.starlark.java.eval.Starlark;
import net.starlark.java.eval.StarlarkBytes;
import net.starlark.java.eval.StarlarkInt;
import net.starlark.java.eval.StarlarkOperators;
import net.starlark.java.eval.StarlarkThread;
import net.starlark.java.eval.Tuple;

import org.bouncycastle.crypto.ExtendedDigest;
import java.util.Arrays;

/** Adapts the Crypto.Hash protocol for providers that accept a digest implementation. */
final class ScriptDigest implements ExtendedDigest {
  private final Object factory;
  private final int digestSize;
  private final int blockSize;
  private Object state;

  ScriptDigest(Object factory, int digestSize, int blockSize) {
    this.factory = factory;
    this.digestSize = digestSize;
    this.blockSize = blockSize;
  }

  static Object call(StarlarkThread thread, Object callable, Object... args)
      throws EvalException, InterruptedException {
    if (Thread.currentThread().isInterrupted()) {
      throw new InterruptedException();
    }
    return Starlark.call(thread, callable, Tuple.of(args), ImmutableMap.of());
  }

  static Object method(StarlarkThread thread, Object value, String method, Object... args)
      throws EvalException, InterruptedException {
    return call(thread, StarlarkOperators.getattr(thread, value, method, null), args);
  }

  static int size(StarlarkThread thread, Object value, String field)
      throws EvalException, InterruptedException {
    Object size = StarlarkOperators.getattr(thread, value, field, Starlark.NONE);
    if (!(size instanceof StarlarkInt number)) {
      throw Starlark.errorf("ValueError: Hash requires a positive %s", field);
    }
    int result = number.toInt(field);
    if (result <= 0) {
      throw Starlark.errorf("ValueError: Hash requires a positive %s", field);
    }
    IntLimits.checkBits(8L * result, field);
    return result;
  }

  static byte[] bytes(Object value, int expectedLength, String description) throws EvalException {
    if (!(value instanceof StarlarkBytes bytes) || bytes.size() != expectedLength) {
      throw Starlark.errorf("ValueError: %s must return %d bytes", description, expectedLength);
    }
    return bytes.toByteArray();
  }

  @Override
  public String getAlgorithmName() {
    return "Crypto.Hash";
  }

  @Override
  public int getDigestSize() {
    return digestSize;
  }

  @Override
  public int getByteLength() {
    return blockSize;
  }

  private Object state(StarlarkThread thread) throws EvalException, InterruptedException {
    if (state == null) {
      state = method(thread, factory, "new");
    }
    return state;
  }

  @Override
  public void update(byte value) {
    update(new byte[] {value}, 0, 1);
  }

  @Override
  public void update(byte[] data, int offset, int length) {
    try {
      StarlarkThread thread = CurrentEvaluation.requireThread();
      // The provider can reuse its buffer after this call. Give the callback its own bytes.
      StarlarkBytes chunk =
          StarlarkBytes.immutableOf(Arrays.copyOfRange(data, offset, offset + length));
      if (state == null && blockSize > 0) {
        // HMAC starts the digest with the pad, using the facade's new(data) convention.
        state = method(thread, factory, "new", chunk);
      } else {
        method(thread, state(thread), "update", chunk);
      }
    } catch (EvalException | InterruptedException e) {
      throw new CallbackFailure(e);
    }
  }

  @Override
  public int doFinal(byte[] output, int offset) {
    try {
      StarlarkThread thread = CurrentEvaluation.requireThread();
      byte[] hash = bytes(method(thread, state(thread), "digest"), digestSize, "Hash digest");
      System.arraycopy(hash, 0, output, offset, digestSize);
      reset();
      return digestSize;
    } catch (EvalException | InterruptedException e) {
      throw new CallbackFailure(e);
    }
  }

  @Override
  public void reset() {
    state = null;
  }

  // Bouncy Castle's Digest methods cannot throw checked exceptions.
  static final class CallbackFailure extends RuntimeException {
    CallbackFailure(Exception cause) {
      super(cause);
    }

    EvalException unwrap() throws InterruptedException {
      if (getCause() instanceof InterruptedException interrupted) {
        throw interrupted;
      }
      return (EvalException) getCause();
    }
  }
}
