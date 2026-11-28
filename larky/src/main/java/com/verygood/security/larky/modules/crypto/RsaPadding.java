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

import com.verygood.security.larky.runtime.CurrentEvaluation;

import java.util.Arrays;

import net.starlark.java.eval.EvalException;
import net.starlark.java.eval.IntLimits;
import net.starlark.java.eval.Starlark;
import net.starlark.java.eval.StarlarkBytes;
import net.starlark.java.eval.StarlarkInt;
import net.starlark.java.eval.StarlarkThread;

import org.bouncycastle.crypto.Digest;
import org.bouncycastle.crypto.generators.MGF1BytesGenerator;
import org.bouncycastle.crypto.params.MGFParameters;
import org.bouncycastle.util.Bytes;

/** PKCS#1 padding for the PyCryptodome facade's pluggable hash, mask and randomness. */
final class RsaPadding {
  private RsaPadding() {}

  @SuppressWarnings("try")
  static byte[] mgf1(StarlarkThread thread, Object hash, byte[] seed, int length, int hashSize)
      throws EvalException, InterruptedException {
    var digest = new ScriptDigest(hash, hashSize, 0);
    try (CurrentEvaluation ignored = CurrentEvaluation.enter(thread)) {
      return mgf1(digest, seed, length);
    } catch (ScriptDigest.CallbackFailure e) {
      throw e.unwrap();
    }
  }

  private static byte[] mgf1(Digest digest, byte[] seed, int length) {
    var generator = new MGF1BytesGenerator(digest);
    byte[] mask = new byte[length];
    generator.init(new MGFParameters(seed));
    generator.generateBytes(mask, 0, length);
    return mask;
  }

  private static byte[] mask(StarlarkThread thread, Object maskFunction, Object hash,
      byte[] seed, int length, int hashSize) throws EvalException, InterruptedException {
    if (Starlark.isNullOrNone(maskFunction)) {
      return mgf1(thread, hash, seed, length, hashSize);
    }
    // Padding reuses the backing array after the callback returns.
    return ScriptDigest.bytes(ScriptDigest.call(thread, maskFunction,
        StarlarkBytes.immutableOf(seed.clone()), StarlarkInt.of(length)), length,
        "Mask generation function");
  }

  private static byte[] hashWithData(StarlarkThread thread, Object hash, StarlarkBytes data,
      int hashSize) throws EvalException, InterruptedException {
    Object state = ScriptDigest.method(thread, hash, "new", data);
    return ScriptDigest.bytes(ScriptDigest.method(thread, state, "digest"), hashSize, "Hash digest");
  }

  static StarlarkBytes encodeOaep(StarlarkThread thread, StarlarkBytes message, int size,
      Object hash, Object maskFunction, StarlarkBytes label, Object random)
      throws EvalException, InterruptedException {
    IntLimits.checkBits(8L * size, "RSA encoding");
    int hashSize = ScriptDigest.size(thread, hash, "digest_size");
    if ((long) size < message.size() + 2L * hashSize + 2) {
      throw Starlark.errorf("ValueError: Plaintext is too long.");
    }
    byte[] db = new byte[size - hashSize - 1];
    byte[] labelHash = hashWithData(thread, hash, label, hashSize);
    System.arraycopy(labelHash, 0, db, 0, hashSize);
    int separator = db.length - message.size() - 1;
    db[separator] = 1;
    System.arraycopy(message.toByteArray(), 0, db, separator + 1, message.size());
    byte[] seed = ScriptDigest.bytes(
        ScriptDigest.call(thread, random, StarlarkInt.of(hashSize)), hashSize, "Random function");
    Bytes.xorTo(db.length, mask(thread, maskFunction, hash, seed, db.length, hashSize), db);
    Bytes.xorTo(seed.length, mask(thread, maskFunction, hash, db, seed.length, hashSize), seed);
    byte[] encoded = new byte[size];
    System.arraycopy(seed, 0, encoded, 1, hashSize);
    System.arraycopy(db, 0, encoded, 1 + hashSize, db.length);
    return StarlarkBytes.immutableOf(encoded);
  }

  static StarlarkBytes decodeOaep(StarlarkThread thread, StarlarkBytes block, Object hash,
      Object maskFunction, StarlarkBytes label) throws EvalException, InterruptedException {
    IntLimits.checkBits(8L * block.size(), "RSA encoding");
    int hashSize = ScriptDigest.size(thread, hash, "digest_size");
    if (block.size() < 2L * hashSize + 2) {
      throw Starlark.errorf("ValueError: Incorrect decryption.");
    }
    return decodeOaep(block.toByteArray(), hashWithData(thread, hash, label, hashSize),
        (seed, length) -> mask(thread, maskFunction, hash, seed, length, hashSize));
  }

  @FunctionalInterface
  private interface Mask {
    byte[] generate(byte[] seed, int length) throws EvalException, InterruptedException;
  }

  private static StarlarkBytes decodeOaep(byte[] encoded, byte[] labelHash, Mask mask)
      throws EvalException, InterruptedException {
    int hashSize = labelHash.length;
    byte[] seed = Arrays.copyOfRange(encoded, 1, 1 + hashSize);
    byte[] db = Arrays.copyOfRange(encoded, 1 + hashSize, encoded.length);
    try {
      Bytes.xorTo(seed.length, mask.generate(db, seed.length), seed);
      Bytes.xorTo(db.length, mask.generate(seed, db.length), db);
      int invalid = encoded[0];
      for (int i = 0; i < hashSize; i++) {
        invalid |= labelHash[i] ^ db[i];
      }
      // Inspect every byte. The first nonzero byte after the hash must be the delimiter.
      int found = 0;
      int separator = 0;
      for (int i = hashSize; i < db.length; i++) {
        int value = db[i] & 0xff;
        int nonzero = (value | -value) >>> 31;
        int first = nonzero & (found ^ 1);
        separator |= i & -first;
        invalid |= first * (value ^ 1);
        found |= nonzero;
      }
      if ((invalid | (found ^ 1)) != 0) {
        throw Starlark.errorf("ValueError: Incorrect decryption.");
      }
      return StarlarkBytes.immutableOf(Arrays.copyOfRange(db, separator + 1, db.length));
    } finally {
      Arrays.fill(encoded, (byte) 0);
      Arrays.fill(seed, (byte) 0);
      Arrays.fill(db, (byte) 0);
    }
  }

  private static final byte PSS_TRAILER = (byte) 0xbc;
  private static final int PSS_ZERO_PREFIX = 8;

  static StarlarkBytes encodePss(StarlarkThread thread, Object messageHash, int bits,
      Object random, Object maskFunction, int saltLength) throws EvalException, InterruptedException {
    IntLimits.checkBits(bits, "RSA encoding");
    int size = (int) ((bits + 7L) / 8);
    int hashSize = ScriptDigest.size(thread, messageHash, "digest_size");
    if (bits <= 0 || saltLength < 0 || size < (long) hashSize + saltLength + 2) {
      throw Starlark.errorf("ValueError: Digest or salt length is too long for the RSA key.");
    }
    byte[] salt = ScriptDigest.bytes(ScriptDigest.call(thread, random, StarlarkInt.of(saltLength)),
        saltLength, "Random function");
    byte[] digest = pssDigest(thread, messageHash, salt, hashSize);
    byte[] db = new byte[size - hashSize - 1];
    db[db.length - saltLength - 1] = 1;
    System.arraycopy(salt, 0, db, db.length - saltLength, saltLength);
    Bytes.xorTo(db.length, mask(thread, maskFunction, messageHash, digest, db.length, hashSize), db);
    db[0] &= 0xff >>> ((8 - (bits & 7)) & 7);
    byte[] block = Arrays.copyOf(db, size);
    System.arraycopy(digest, 0, block, db.length, hashSize);
    block[size - 1] = PSS_TRAILER;
    return StarlarkBytes.immutableOf(block);
  }

  static void verifyPss(StarlarkThread thread, Object messageHash, StarlarkBytes encoded,
      int bits, Object maskFunction, int saltLength) throws EvalException, InterruptedException {
    IntLimits.checkBits(bits, "RSA encoding");
    int size = (int) ((bits + 7L) / 8);
    int hashSize = ScriptDigest.size(thread, messageHash, "digest_size");
    if (bits <= 0 || saltLength < 0 || size < (long) hashSize + saltLength + 2
        || encoded.size() != size) {
      throw Starlark.errorf("ValueError: Incorrect signature");
    }
    byte[] block = encoded.toByteArray();
    int firstByteMask = 0xff >>> ((8 - (bits & 7)) & 7);
    if (block[size - 1] != PSS_TRAILER || ((block[0] & 0xff) & ~firstByteMask) != 0) {
      throw Starlark.errorf("ValueError: Incorrect signature");
    }
    int dbLength = size - hashSize - 1;
    byte[] db = Arrays.copyOf(block, dbLength);
    byte[] digest = Arrays.copyOfRange(block, dbLength, size - 1);
    Bytes.xorTo(dbLength, mask(thread, maskFunction, messageHash, digest, dbLength, hashSize), db);
    db[0] &= firstByteMask;
    int delimiter = dbLength - saltLength - 1;
    int invalid = db[delimiter] ^ 1;
    for (int i = 0; i < delimiter; i++) {
      invalid |= db[i];
    }
    if (invalid != 0) {
      throw Starlark.errorf("ValueError: Incorrect signature");
    }
    byte[] salt = Arrays.copyOfRange(db, delimiter + 1, db.length);
    byte[] expected = pssDigest(thread, messageHash, salt, hashSize);
    if (!org.bouncycastle.util.Arrays.constantTimeAreEqual(expected, digest)) {
      throw Starlark.errorf("ValueError: Incorrect signature");
    }
  }

  private static byte[] pssDigest(StarlarkThread thread, Object messageHash, byte[] salt,
      int hashSize) throws EvalException, InterruptedException {
    byte[] digest = ScriptDigest.bytes(
        ScriptDigest.method(thread, messageHash, "digest"), hashSize, "Message digest");
    byte[] input = new byte[PSS_ZERO_PREFIX + hashSize + salt.length];
    System.arraycopy(digest, 0, input, PSS_ZERO_PREFIX, digest.length);
    System.arraycopy(salt, 0, input, PSS_ZERO_PREFIX + hashSize, salt.length);
    Object state = ScriptDigest.method(thread, messageHash, "new");
    ScriptDigest.method(thread, state, "update", StarlarkBytes.immutableOf(input));
    return ScriptDigest.bytes(ScriptDigest.method(thread, state, "digest"), hashSize, "Hash digest");
  }
}
