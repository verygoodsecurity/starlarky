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

import net.starlark.java.annot.StarlarkBuiltin;
import net.starlark.java.eval.Printer;
import net.starlark.java.eval.StarlarkSemantics;
import net.starlark.java.eval.StarlarkValue;
import org.bouncycastle.crypto.ExtendedDigest;
import org.bouncycastle.crypto.digests.MD5Digest;
import org.bouncycastle.crypto.digests.SHA1Digest;
import org.bouncycastle.crypto.digests.SHA224Digest;
import org.bouncycastle.crypto.digests.SHA256Digest;
import org.bouncycastle.crypto.digests.SHA384Digest;
import org.bouncycastle.crypto.digests.SHA512Digest;

/**
 * The hash algorithm of one of the stock Crypto.Hash modules (MD5, SHA1, SHA224, SHA256, SHA384,
 * SHA512), which each module carries as {@code _larky_stock_hash}. Java code that receives a
 * module as a digestmod computes the hash itself only when it carries one of these; any other
 * digestmod is called as a Starlark object. A token stands for its algorithm: whatever carries
 * it, Java computes that algorithm.
 */
@StarlarkBuiltin(name = "stock_hash", documented = false)
public enum StockHash implements StarlarkValue {
  MD5(16, 64),
  SHA1(20, 64),
  SHA224(28, 64),
  SHA256(32, 64),
  SHA384(48, 128),
  SHA512(64, 128);

  private final int digestSize;
  private final int blockSize;

  StockHash(int digestSize, int blockSize) {
    this.digestSize = digestSize;
    this.blockSize = blockSize;
  }

  public int digestSize() {
    return digestSize;
  }

  public int blockSize() {
    return blockSize;
  }

  public ExtendedDigest newDigest() {
    return switch (this) {
      case MD5 -> new MD5Digest();
      case SHA1 -> new SHA1Digest();
      case SHA224 -> new SHA224Digest();
      case SHA256 -> new SHA256Digest();
      case SHA384 -> new SHA384Digest();
      case SHA512 -> new SHA512Digest();
    };
  }

  @Override
  public boolean isImmutable() {
    return true;
  }

  @Override
  public void repr(Printer printer, StarlarkSemantics semantics) {
    printer.append("<stock hash ").append(name()).append(">");
  }
}
