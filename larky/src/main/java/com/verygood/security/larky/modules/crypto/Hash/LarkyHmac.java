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

import com.verygood.security.larky.modules.BinasciiModule;
import com.verygood.security.larky.objects.LarkyNativeClass;
import com.verygood.security.larky.objects.LarkyNativeObject;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import net.starlark.java.annot.Param;
import net.starlark.java.annot.ParamType;
import net.starlark.java.annot.StarlarkBuiltin;
import net.starlark.java.annot.StarlarkMethod;
import net.starlark.java.eval.EvalException;
import net.starlark.java.eval.Mutability;
import net.starlark.java.eval.Starlark;
import net.starlark.java.eval.StarlarkBytes;
import net.starlark.java.eval.StarlarkInt;
import net.starlark.java.eval.StarlarkThread;
import net.starlark.java.ext.ByteList;
import org.bouncycastle.crypto.ExtendedDigest;
import org.bouncycastle.util.Memoable;

/**
 * Crypto.Hash.HMAC's HMAC object for one of Larky's hash modules, computed in Java: the same
 * steps as HMAC.star (RFC 2104, as pycryptodome 3.10.1 runs them), with the module's algorithm.
 * Scripts see the HMAC.star function as its {@code __class__} and its attributes and methods as
 * HMAC.star's: digest_size, update, copy, digest, hexdigest, verify, hexverify.
 */
@StarlarkBuiltin(name = "HMAC", documented = false)
public final class LarkyHmac extends LarkyNativeObject {

  static final LarkyNativeClass<LarkyHmac> CLASS = LarkyNativeClass.named("HMAC", LarkyHmac.class)
      .property("digest_size", (self, thread) -> StarlarkInt.of(self.algorithm.digestSize()))
      .property("_digestmod", (self, thread) -> self.digestmod)
      .build();

  private final HashAlgorithm algorithm;
  private final Object digestmod;
  // H(key ^ ipad || message so far) and H(key ^ opad), as HMAC.star's _inner and _outer
  private final ExtendedDigest inner;
  private final ExtendedDigest outer;

  private LarkyHmac(Object cls, HashAlgorithm algorithm, Object digestmod, ExtendedDigest inner,
      ExtendedDigest outer, Mutability mutability) {
    super(CLASS, cls, mutability);
    this.algorithm = algorithm;
    this.digestmod = digestmod;
    this.inner = inner;
    this.outer = outer;
  }

  /** HMAC.star's __init__: the key padded (or hashed, if longer than a block) to the block size. */
  public static LarkyHmac create(Object cls, HashAlgorithm algorithm, Object digestmod, byte[] key, byte[] msg,
      Mutability mutability) {
    int block = algorithm.blockSize();
    byte[] key0 = new byte[block];
    if (key.length <= block) {
      System.arraycopy(key, 0, key0, 0, key.length);
    } else {
      byte[] hashed = finish(algorithm.newDigest(), key);
      System.arraycopy(hashed, 0, key0, 0, hashed.length);
    }
    byte[] ipad = new byte[block];
    byte[] opad = new byte[block];
    for (int i = 0; i < block; i++) {
      ipad[i] = (byte) (key0[i] ^ 0x36);
      opad[i] = (byte) (key0[i] ^ 0x5c);
    }
    ExtendedDigest inner = algorithm.newDigest();
    inner.update(ipad, 0, block);
    inner.update(msg, 0, msg.length);
    ExtendedDigest outer = algorithm.newDigest();
    outer.update(opad, 0, block);
    return new LarkyHmac(cls, algorithm, digestmod, inner, outer, mutability);
  }

  private static byte[] finish(ExtendedDigest digest, byte[] data) {
    digest.update(data, 0, data.length);
    byte[] out = new byte[digest.getDigestSize()];
    digest.doFinal(out, 0);
    return out;
  }

  private static ExtendedDigest copyOf(ExtendedDigest digest) {
    return (ExtendedDigest) ((Memoable) digest).copy();
  }

  private byte[] tag() {
    byte[] innerHash = new byte[algorithm.digestSize()];
    copyOf(inner).doFinal(innerHash, 0);
    return finish(copyOf(outer), innerHash);
  }

  @StarlarkMethod(name = "update", doc = "Authenticate the next chunk of message.",
      parameters = {@Param(name = "msg", named = true, allowedTypes = {@ParamType(type = StarlarkBytes.class)})})
  public LarkyHmac update(StarlarkBytes msg) throws EvalException {
    checkMutable();
    byte[] data = msg.toByteArray();
    inner.update(data, 0, data.length);
    return this;
  }

  @StarlarkMethod(name = "copy", doc = "Return a copy (\"clone\") of the HMAC object.", useStarlarkThread = true)
  public LarkyHmac copy(StarlarkThread thread) {
    return new LarkyHmac(constructor(), algorithm, digestmod, copyOf(inner), copyOf(outer), thread.mutability());
  }

  @StarlarkMethod(name = "digest", doc = "Return the binary MAC tag of the message authenticated so far.",
      useStarlarkThread = true)
  public StarlarkBytes digest(StarlarkThread thread) throws EvalException {
    return StarlarkBytes.of(thread.mutability(), tag());
  }

  @StarlarkMethod(name = "hexdigest", doc = "Return the printable MAC tag of the message authenticated so far.")
  public String hexdigest() {
    return ByteList.wrap(tag()).hex();
  }

  @StarlarkMethod(name = "verify", doc = "Verify that a given binary MAC is valid.",
      parameters = {@Param(name = "mac_tag", named = true, allowedTypes = {@ParamType(type = StarlarkBytes.class)})})
  public void verify(StarlarkBytes macTag) throws EvalException {
    if (!MessageDigest.isEqual(macTag.toByteArray(), tag())) {
      throw Starlark.errorf("ValueError(\"MAC check failed\")");
    }
  }

  @StarlarkMethod(name = "hexverify", doc = "Verify that a given printable MAC is valid.",
      parameters = {@Param(name = "hex_mac_tag", named = true)}, useStarlarkThread = true)
  public void hexverify(Object hexMacTag, StarlarkThread thread) throws EvalException {
    // HMAC.star: self.verify(unhexlify(tobytes(hex_mac_tag)))
    Object hex;
    if (hexMacTag instanceof String s) {
      hex = StarlarkBytes.immutableOf(s.getBytes(StandardCharsets.ISO_8859_1));
    } else if (hexMacTag instanceof StarlarkInt i) {
      hex = StarlarkBytes.immutableOf(new byte[] {(byte) i.toIntUnchecked()});
    } else {
      hex = hexMacTag;
    }
    verify(BinasciiModule.INSTANCE.a2b_hex(hex, thread));
  }

  @StarlarkMethod(name = "_pbkdf2_hmac_assist", documented = false,
      parameters = {@Param(name = "first_digest"), @Param(name = "iterations")})
  public Object pbkdf2HmacAssist(Object firstDigest, Object iterations) throws EvalException {
    throw Starlark.errorf("ValueError: Error IMPLEMENT ME with PBKDF2-HMAC assist");
  }

}
