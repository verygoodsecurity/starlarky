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

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.verygood.security.larky.objects.LarkyNativeClass;
import com.verygood.security.larky.objects.LarkyNativeObject;
import java.math.BigInteger;
import javax.annotation.Nullable;
import net.starlark.java.annot.Param;
import net.starlark.java.annot.StarlarkBuiltin;
import net.starlark.java.annot.StarlarkMethod;
import net.starlark.java.eval.Dict;
import net.starlark.java.eval.EvalException;
import net.starlark.java.eval.Mutability;
import net.starlark.java.eval.Printer;
import net.starlark.java.eval.Starlark;
import net.starlark.java.eval.StarlarkEvalWrapper;
import net.starlark.java.eval.StarlarkInt;
import net.starlark.java.eval.StarlarkSemantics;
import net.starlark.java.eval.StarlarkThread;
import org.bouncycastle.crypto.params.RSAPrivateCrtKeyParameters;

/**
 * pycryptodome's {@code RsaKey} (Crypto.PublicKey.RSA), with the same attributes and methods.
 *
 * <p>Its components are fixed when it is built: {@code n}, {@code e}, {@code d}, {@code p},
 * {@code q} and {@code u} are read-only, as they are in pycryptodome. A key built with the
 * consistency checks holds the CRT parameters of its private operation, computed from {@code d},
 * {@code p} and {@code q} once, since nothing can change them afterwards. Scripts see the function
 * that built a key ({@code RSA.RsaKey}) as its {@code __class__}; {@code export_key} calls back
 * into the Starlark exporter of Crypto.PublicKey.RSA.
 */
@StarlarkBuiltin(name = "_RsaKey", documented = false)
public final class LarkyRsaKey extends LarkyNativeObject {

  static final LarkyNativeClass<LarkyRsaKey> CLASS = LarkyNativeClass.named("_RsaKey", LarkyRsaKey.class)
      .property("n", (self, thread) -> StarlarkInt.of(self.n))
      .property("e", (self, thread) -> StarlarkInt.of(self.e))
      .property("d", (self, thread) -> self.privateComponent(self.d, "_d",
          "AttributeError(\"No private exponent available for public keys\")"))
      .property("p", (self, thread) -> self.privateComponent(self.p, "_p",
          "AttributeError: No CRT component \"p\" available for public keys"))
      .property("q", (self, thread) -> self.privateComponent(self.q, "_q",
          "AttributeError: No CRT component \"q\" available for public keys"))
      .property("u", (self, thread) -> self.privateComponent(self.u, "_u",
          "AttributeError: No CRT component \"u\" available for public keys"))
      .build();

  private final Object exporter;
  private final BigInteger n;
  private final BigInteger e;
  @Nullable private final BigInteger d;
  @Nullable private final BigInteger p;
  @Nullable private final BigInteger q;
  @Nullable private final BigInteger u;
  // The CRT parameters of a key that passed the consistency checks, or null.
  @Nullable private final RSAPrivateCrtKeyParameters crt;

  LarkyRsaKey(Object cls, Object exporter, Mutability mutability, BigInteger n, BigInteger e,
      @Nullable BigInteger d, @Nullable BigInteger p, @Nullable BigInteger q, @Nullable BigInteger u,
      @Nullable RSAPrivateCrtKeyParameters crt) {
    super(CLASS, cls, mutability);
    this.exporter = exporter;
    this.n = n;
    this.e = e;
    this.d = d;
    this.p = p;
    this.q = q;
    this.u = u;
    this.crt = crt;
  }

  BigInteger modulus() {
    return n;
  }

  BigInteger publicExponent() {
    return e;
  }

  @Nullable
  BigInteger privateExponent() {
    return d;
  }

  @Nullable
  BigInteger primeP() {
    return p;
  }

  @Nullable
  BigInteger primeQ() {
    return q;
  }

  @Nullable
  BigInteger coefficient() {
    return u;
  }

  private Object privateComponent(@Nullable BigInteger value, String field, String publicKeyError)
      throws EvalException {
    if (d == null) {
      throw Starlark.errorf("%s", publicKeyError);
    }
    if (value == null) {
      throw Starlark.errorf("AttributeError: '_RsaKey' object has no attribute '%s'", field);
    }
    return StarlarkInt.of(value);
  }

  private BigInteger required(@Nullable BigInteger value, String field) throws EvalException {
    if (value == null) {
      throw Starlark.errorf("AttributeError: '_RsaKey' object has no attribute '%s'", field);
    }
    return value;
  }

  @StarlarkMethod(name = "has_private", doc = "Whether this is an RSA private key")
  public boolean hasPrivate() {
    return d != null;
  }

  @StarlarkMethod(name = "can_encrypt", documented = false)
  public boolean canEncrypt() {
    return true;
  }

  @StarlarkMethod(name = "can_sign", documented = false)
  public boolean canSign() {
    return true;
  }

  @StarlarkMethod(name = "size_in_bits", doc = "Size of the RSA modulus in bits")
  public StarlarkInt sizeInBits() throws EvalException {
    return StarlarkInt.of(bits());
  }

  @StarlarkMethod(name = "size_in_bytes", doc = "The minimal amount of bytes that can hold the RSA modulus")
  public StarlarkInt sizeInBytes() throws EvalException {
    return StarlarkInt.of((bits() - 1) / 8 + 1);
  }

  private int bits() throws EvalException {
    // Crypto.Math.Numbers.Integer.size_in_bits
    if (n.signum() < 0) {
      throw Starlark.errorf("ValueError: Conversion only valid for non-negative numbers");
    }
    return n.signum() == 0 ? 1 : n.bitLength();
  }

  @StarlarkMethod(name = "_to_dict", documented = false, useStarlarkThread = true)
  public Dict<String, StarlarkInt> toDict(StarlarkThread thread) throws EvalException {
    var dict = Dict.<String, StarlarkInt>builder().put("n", StarlarkInt.of(n)).put("e", StarlarkInt.of(e));
    if (d != null) {
      dict.put("d", StarlarkInt.of(d))
          .put("p", StarlarkInt.of(required(p, "_p")))
          .put("q", StarlarkInt.of(required(q, "_q")))
          .put("u", StarlarkInt.of(required(u, "_u")));
    }
    return dict.build(thread.mutability());
  }

  @StarlarkMethod(name = "public_key", doc = "A matching RSA public key.", useStarlarkThread = true)
  public LarkyRsaKey publicKey(StarlarkThread thread) {
    return new LarkyRsaKey(constructor(), exporter, thread.mutability(), n, e, null, null, null, null, null);
  }

  @StarlarkMethod(name = "publickey", documented = false, useStarlarkThread = true)
  public LarkyRsaKey publickey(StarlarkThread thread) {
    return publicKey(thread);
  }

  // Equality, as pycryptodome's __eq__: the same kind of key, n and e, and d for private keys.

  private boolean sameKey(LarkyRsaKey other) {
    if (hasPrivate() != other.hasPrivate() || !n.equals(other.n) || !e.equals(other.e)) {
      return false;
    }
    return !hasPrivate() || d.equals(other.d);
  }

  @StarlarkMethod(name = "__eq__", documented = false, parameters = {@Param(name = "other", named = true)}, useStarlarkThread = true)
  public boolean eq(Object other, StarlarkThread thread) throws EvalException, InterruptedException {
    if (other instanceof LarkyRsaKey key) {
      return sameKey(key);
    }
    // Any other object is compared through the attributes pycryptodome reads.
    Object otherHasPrivate = Starlark.call(thread,
        Starlark.getattr(thread.mutability(), thread.getSemantics(), other, "has_private", null),
        ImmutableList.of(), ImmutableMap.of());
    if (hasPrivate() != Starlark.truth(otherHasPrivate)) {
      return false;
    }
    if (!StarlarkInt.of(n).equals(attr(thread, other, "n")) || !StarlarkInt.of(e).equals(attr(thread, other, "e"))) {
      return false;
    }
    return !hasPrivate() || StarlarkInt.of(d).equals(attr(thread, other, "d"));
  }

  private static Object attr(StarlarkThread thread, Object value, String name)
      throws EvalException, InterruptedException {
    return Starlark.getattr(thread.mutability(), thread.getSemantics(), value, name, null);
  }

  @StarlarkMethod(name = "__ne__", documented = false, parameters = {@Param(name = "other", named = true)}, useStarlarkThread = true)
  public boolean ne(Object other, StarlarkThread thread) throws EvalException, InterruptedException {
    return !eq(other, thread);
  }

  @Override
  public boolean equals(Object obj) {
    // As for the struct this replaces, == compares keys and nothing else.
    return this == obj || (obj instanceof LarkyRsaKey key && sameKey(key));
  }

  @Override
  public int hashCode() {
    return n.hashCode();
  }

  @Override
  public void checkHashable() throws EvalException {
    // pycryptodome's RsaKey defines __eq__ without __hash__.
    throw Starlark.errorf("unhashable type: '%s'", typeName());
  }

  // repr and str

  private String reprText() throws EvalException {
    StringBuilder text = new StringBuilder("RsaKey(n=").append(n).append(", e=").append(e);
    if (d != null) {
      text.append(", d=").append(d)
          .append(", p=").append(required(p, "_p"))
          .append(", q=").append(required(q, "_q"))
          .append(", u=").append(required(u, "_u"));
    }
    return text.append(')').toString();
  }

  private String strText() {
    return d != null ? "Private RSA key" : "Public RSA key";
  }

  @Override
  public void repr(Printer printer, StarlarkSemantics semantics) {
    try {
      printer.append(reprText());
    } catch (EvalException e) {
      throw new StarlarkEvalWrapper.Exc.RuntimeEvalException(e, getCurrentThread());
    }
  }

  @Override
  public void str(Printer printer, StarlarkSemantics semantics) {
    printer.append(strText());
  }

  @Override
  public String __str__() {
    return strText();
  }

  @StarlarkMethod(name = "__repr__", documented = false)
  public String reprMethod() throws EvalException {
    return reprText();
  }

  @StarlarkMethod(name = "__str__", documented = false)
  public String strMethod() {
    return strText();
  }

  // The raw RSA operations, used by the ciphers and signature schemes

  @StarlarkMethod(name = "_encrypt", documented = false, parameters = {@Param(name = "plaintext", named = true)},
      useStarlarkThread = true)
  public StarlarkInt encryptRaw(Object plaintext, StarlarkThread thread)
      throws EvalException, InterruptedException {
    BigInteger value = CryptoMathModule.indexOf(plaintext, thread, "_encrypt", "plaintext");
    // As written in pycryptodome 3.10: only a negative value fails here; the engine rejects >= n.
    if (value.signum() < 0 && value.compareTo(n) < 0) {
      throw Starlark.errorf("ValueError: Plaintext too large");
    }
    return StarlarkInt.of(CryptoPublicKeyModule.encryptRaw(n, e, value));
  }

  @StarlarkMethod(name = "_decrypt", documented = false, parameters = {@Param(name = "ciphertext", named = true)})
  public StarlarkInt decryptRaw(Object ciphertext) throws EvalException {
    if (d == null) {
      throw Starlark.errorf("TypeError: This is not a private key");
    }
    if (!(ciphertext instanceof StarlarkInt input)) {
      throw Starlark.errorf("_decrypt(ciphertext=…) expected `int`; got %s", Starlark.type(ciphertext));
    }
    return StarlarkInt.of(CryptoPublicKeyModule.privateOperation(
        n, e, d, p != null && q != null ? p : null, p != null && q != null ? q : null,
        input.toBigInteger(), crt));
  }

  @StarlarkMethod(name = "export_key", doc = "Export this RSA key.",
      parameters = {
          @Param(name = "format", defaultValue = "'PEM'", named = true),
          @Param(name = "passphrase", defaultValue = "None", named = true),
          @Param(name = "pkcs", defaultValue = "1", named = true),
          @Param(name = "protection", defaultValue = "None", named = true),
          @Param(name = "randfunc", defaultValue = "None", named = true)},
      useStarlarkThread = true)
  public Object exportKey(Object format, Object passphrase, Object pkcs, Object protection,
      Object randfunc, StarlarkThread thread) throws EvalException, InterruptedException {
    return Starlark.call(thread, exporter,
        ImmutableList.of(this, format, passphrase, pkcs, protection, randfunc), ImmutableMap.of());
  }

  @StarlarkMethod(name = "exportKey", documented = false,
      parameters = {
          @Param(name = "format", defaultValue = "'PEM'", named = true),
          @Param(name = "passphrase", defaultValue = "None", named = true),
          @Param(name = "pkcs", defaultValue = "1", named = true),
          @Param(name = "protection", defaultValue = "None", named = true),
          @Param(name = "randfunc", defaultValue = "None", named = true)},
      useStarlarkThread = true)
  public Object exportKeyLegacy(Object format, Object passphrase, Object pkcs, Object protection,
      Object randfunc, StarlarkThread thread) throws EvalException, InterruptedException {
    return exportKey(format, passphrase, pkcs, protection, randfunc, thread);
  }

  // Methods of PyCrypto that pycryptodome no longer supports

  @StarlarkMethod(name = "sign", documented = false, parameters = {@Param(name = "M", named = true), @Param(name = "K", named = true)})
  public Object sign(Object m, Object k) throws EvalException {
    throw Starlark.errorf("NotImplementedError(\"Use module Crypto.Signature.pkcs1_15 instead\")");
  }

  @StarlarkMethod(name = "verify", documented = false,
      parameters = {@Param(name = "M", named = true), @Param(name = "signature", named = true)})
  public Object verify(Object m, Object signature) throws EvalException {
    throw Starlark.errorf("NotImplementedError(\"Use module Crypto.Signature.pkcs1_15 instead\")");
  }

  @StarlarkMethod(name = "encrypt", documented = false,
      parameters = {@Param(name = "plaintext", named = true), @Param(name = "K", named = true)})
  public Object encrypt(Object plaintext, Object k) throws EvalException {
    throw Starlark.errorf("NotImplementedError(\"Use module Crypto.Cipher.PKCS1_OAEP instead\")");
  }

  @StarlarkMethod(name = "decrypt", documented = false, parameters = {@Param(name = "ciphertext", named = true)})
  public Object decrypt(Object ciphertext) throws EvalException {
    throw Starlark.errorf("NotImplementedError(\"Use module Crypto.Cipher.PKCS1_OAEP instead\")");
  }

  @StarlarkMethod(name = "blind", documented = false, parameters = {@Param(name = "M", named = true), @Param(name = "B", named = true)})
  public Object blind(Object m, Object b) throws EvalException {
    throw Starlark.errorf(" NotImplementedError");
  }

  @StarlarkMethod(name = "unblind", documented = false, parameters = {@Param(name = "M", named = true), @Param(name = "B", named = true)})
  public Object unblind(Object m, Object b) throws EvalException {
    throw Starlark.errorf(" NotImplementedError");
  }

  @StarlarkMethod(name = "size", documented = false)
  public Object size() throws EvalException {
    throw Starlark.errorf(" NotImplementedError");
  }

  /** The components a script passes to RSA.RsaKey(**kwargs), as _RsaKey reads them. */
  static final ImmutableList<String> COMPONENTS = ImmutableList.of("n", "e", "d", "p", "q", "u");

  static boolean isComponent(String name) {
    return COMPONENTS.contains(name);
  }
}
