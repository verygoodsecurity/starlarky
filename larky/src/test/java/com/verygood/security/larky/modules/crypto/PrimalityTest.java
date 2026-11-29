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

import static com.google.common.truth.Truth.assertWithMessage;

import java.math.BigInteger;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class PrimalityTest {

  private static final SecureRandom RANDOM = new SecureRandom();

  private static void check(BigInteger n) {
    assertWithMessage("%s-bit %s", n.bitLength(), n.bitLength() <= 64 ? n : "number")
        .that(Primality.isProbablePrime(n, RANDOM)).isEqualTo(n.isProbablePrime(200));
  }

  @Test
  void agreesOnPrimesAndRsaModuli() {
    Random random = new Random(29);
    for (int bits : new int[] {512, 1024, 1536, 2048}) {
      for (int i = 0; i < 40; i++) {
        BigInteger p = BigInteger.probablePrime(bits, random);
        BigInteger q = BigInteger.probablePrime(bits, random);
        check(p);
        check(p.multiply(q));
        check(p.multiply(p));
        check(p.multiply(BigInteger.valueOf(3)));
        check(p.add(BigInteger.TWO));
      }
    }
  }

  @Test
  void agreesOnPseudoprimesAndSmallNumbers() {
    List<BigInteger> hard = new ArrayList<>();
    // Carmichael numbers and strong pseudoprimes to several bases
    for (long n : new long[] {561, 1105, 1729, 2465, 2821, 6601, 8911, 41041, 62745, 63973, 2047, 1373653,
        25326001, 3215031751L, 2152302898747L, 3474749660383L, 341550071728321L}) {
      hard.add(BigInteger.valueOf(n));
    }
    hard.add(new BigInteger("3825123056546413051"));
    hard.add(new BigInteger("318665857834031151167461"));
    hard.add(new BigInteger("3317044064679887385961981"));
    hard.forEach(PrimalityTest::check);
    for (int n = 2; n <= 5000; n++) {
      check(BigInteger.valueOf(n));
    }
  }

  @Test
  void usesPycryptodomesRoundsBySize() {
    assertWithMessage("1024 bits").that(Primality.millerRabinRounds(1024)).isEqualTo(4);
    assertWithMessage("512 bits").that(Primality.millerRabinRounds(512)).isEqualTo(7);
    assertWithMessage("2048 bits").that(Primality.millerRabinRounds(2048)).isEqualTo(2);
    assertWithMessage("4096 bits").that(Primality.millerRabinRounds(4096)).isEqualTo(1);
    assertWithMessage("100 bits").that(Primality.millerRabinRounds(100)).isEqualTo(30);
  }
}
