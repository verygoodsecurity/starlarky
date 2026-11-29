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

import com.google.common.primitives.ImmutableIntArray;
import java.math.BigInteger;
import java.security.SecureRandom;
import org.bouncycastle.math.Primes;

/**
 * pycryptodome 3.10.1's {@code Crypto.Math.Primality.test_probable_prime}: trial division by the
 * 100 smallest primes, as many Miller-Rabin rounds as the candidate's size needs for a false
 * positive probability below 10^-30 on a random candidate (4 at 1024 bits), then the Lucas test of
 * FIPS 186-4 C.3.3. pycryptodome's construct() checks RSA factors with it.
 */
final class Primality {
  private Primality() {}

  // test_probable_prime's mr_ranges: below MR_BOUNDS[i] bits, MR_ROUNDS[i] Miller-Rabin rounds
  private static final ImmutableIntArray MR_BOUNDS =
      ImmutableIntArray.of(220, 280, 390, 512, 620, 740, 890, 1200, 1700, 3700);
  private static final ImmutableIntArray MR_ROUNDS = ImmutableIntArray.of(30, 20, 15, 10, 7, 6, 5, 4, 3, 2);

  private static final ImmutableIntArray SIEVE = ImmutableIntArray.copyOf(smallPrimes(100));

  private static final BigInteger THREE = BigInteger.valueOf(3);
  private static final BigInteger FIVE = BigInteger.valueOf(5);

  private static int[] smallPrimes(int count) {
    int[] primes = new int[count];
    int found = 0;
    for (int candidate = 2; found < count; candidate++) {
      boolean prime = true;
      for (int i = 0; i < found && primes[i] * primes[i] <= candidate; i++) {
        if (candidate % primes[i] == 0) {
          prime = false;
          break;
        }
      }
      if (prime) {
        primes[found++] = candidate;
      }
    }
    return primes;
  }

  static int millerRabinRounds(int bitSize) {
    for (int i = 0; i < MR_BOUNDS.length(); i++) {
      if (bitSize < MR_BOUNDS.get(i)) {
        return MR_ROUNDS.get(i);
      }
    }
    return 1;
  }

  /** Whether {@code candidate} is a probable prime, as test_probable_prime decides. */
  static boolean isProbablePrime(BigInteger candidate, SecureRandom random) {
    if (candidate.signum() > 0 && candidate.bitLength() <= 31) {
      int small = candidate.intValue();
      if (SIEVE.contains(small)) {
        return true;
      }
    }
    for (int i = 0; i < SIEVE.length(); i++) {
      if (candidate.mod(BigInteger.valueOf(SIEVE.get(i))).signum() == 0) {
        return false;
      }
    }
    return millerRabin(candidate, millerRabinRounds(candidate.bitLength()), random) && lucas(candidate);
  }

  /** FIPS 186-4 C.3.1, with random bases in [2, candidate - 2]. */
  static boolean millerRabin(BigInteger candidate, int iterations, SecureRandom random) {
    if (isOneTwoThreeOrFive(candidate)) {
      return true;
    }
    if (candidate.signum() <= 0 || !candidate.testBit(0)) {
      return false;
    }
    return Primes.isMRProbablePrime(candidate, random, iterations);
  }

  /** FIPS 186-4 C.3.3: the Lucas test with P = 1 and the first D in 5, -7, 9, ... with (D/n) = -1. */
  static boolean lucas(BigInteger n) {
    if (isOneTwoThreeOrFive(n)) {
      return true;
    }
    if (n.signum() <= 0 || !n.testBit(0) || isPerfectSquare(n)) {
      return false;
    }
    long d = 5;
    while (true) {
      BigInteger value = BigInteger.valueOf(d);
      if (!n.equals(value) && !n.equals(value.negate())) {
        int symbol = jacobi(value, n);
        if (symbol == 0) {
          return false;
        }
        if (symbol == -1) {
          break;
        }
      }
      d = d > 0 ? -(d + 2) : -(d - 2);
    }
    BigInteger bigD = BigInteger.valueOf(d);
    BigInteger k = n.add(BigInteger.ONE);
    BigInteger u = BigInteger.ONE;
    BigInteger v = BigInteger.ONE;
    for (int i = k.bitLength() - 2; i >= 0; i--) {
      BigInteger uTemp = u.multiply(v).mod(n);
      BigInteger vTemp = v.multiply(v).add(u.multiply(u).multiply(bigD));
      vTemp = halve(vTemp, n);
      if (k.testBit(i)) {
        u = halve(uTemp.add(vTemp), n);
        v = halve(vTemp.add(uTemp.multiply(bigD)), n);
      } else {
        u = uTemp;
        v = vTemp;
      }
    }
    return u.signum() == 0;
  }

  // (x + n if x is odd) / 2 mod n, as the Lucas test's halving steps
  private static BigInteger halve(BigInteger x, BigInteger n) {
    return (x.testBit(0) ? x.add(n) : x).shiftRight(1).mod(n);
  }

  private static boolean isOneTwoThreeOrFive(BigInteger n) {
    return n.equals(BigInteger.ONE) || n.equals(BigInteger.TWO) || n.equals(THREE) || n.equals(FIVE);
  }

  private static boolean isPerfectSquare(BigInteger n) {
    BigInteger root = n.sqrt();
    return root.multiply(root).equals(n);
  }

  /** The Jacobi symbol (a/n) for odd positive n. */
  static int jacobi(BigInteger a, BigInteger n) {
    a = a.mod(n);
    int t = 1;
    BigInteger eight = BigInteger.valueOf(8);
    BigInteger four = BigInteger.valueOf(4);
    while (a.signum() != 0) {
      while (!a.testBit(0)) {
        a = a.shiftRight(1);
        int r = n.mod(eight).intValue();
        if (r == 3 || r == 5) {
          t = -t;
        }
      }
      BigInteger swap = a;
      a = n;
      n = swap;
      if (a.mod(four).intValue() == 3 && n.mod(four).intValue() == 3) {
        t = -t;
      }
      a = a.mod(n);
    }
    return n.equals(BigInteger.ONE) ? t : 0;
  }
}
