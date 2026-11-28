package com.verygood.security.larky.modules.crypto;

import com.verygood.security.larky.modules.utils.ByteArrayUtil;
import com.verygood.security.larky.modules.utils.NumOpsUtils;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import java.math.BigInteger;
import org.bouncycastle.util.BigIntegers;
import java.security.SecureRandom;
import net.starlark.java.annot.Param;
import net.starlark.java.annot.ParamType;
import net.starlark.java.annot.StarlarkMethod;
import net.starlark.java.eval.EvalException;
import net.starlark.java.eval.Starlark;
import net.starlark.java.eval.StarlarkBytes;
import net.starlark.java.eval.StarlarkFloat;
import net.starlark.java.eval.IntLimits;
import net.starlark.java.eval.StarlarkInt;
import net.starlark.java.eval.StarlarkThread;
import net.starlark.java.eval.StarlarkValue;
import net.starlark.java.eval.Tuple;
import org.bouncycastle.crypto.CryptoServicesRegistrar;
import org.bouncycastle.math.Primes;


@com.google.errorprone.annotations.Immutable
public class CryptoMathModule implements StarlarkValue {

  public static final CryptoMathModule INSTANCE = new CryptoMathModule();
  private static final BigInteger MAX_LONG = BigInteger.valueOf(Long.MAX_VALUE);

  @StarlarkMethod(name = "_prime_sieve", doc = "The first 10,000 primes.", structField = true)
  public Tuple primeSieve() {
    return PrimeSieve.VALUES;
  }

  private static final class PrimeSieve {
    private static final Tuple VALUES = build();

    private static Tuple build() {
      // 104,729 is the 10,000th prime.
      boolean[] composite = new boolean[104_730];
      for (int prime = 2; prime * prime < composite.length; prime++) {
        if (!composite[prime]) {
          for (int multiple = prime * prime; multiple < composite.length; multiple += prime) {
            composite[multiple] = true;
          }
        }
      }
      Object[] primes = new Object[10_000];
      int index = 0;
      for (int candidate = 2; candidate < composite.length; candidate++) {
        if (!composite[candidate]) {
          primes[index++] = StarlarkInt.of(candidate);
        }
      }
      return Tuple.of(primes);
    }
  }

  @StarlarkMethod(name = "jacobi_number",
      doc = "Computes Jacobi(p,n).\n" +
            " Assumes n positive, odd, n>=3.\n" +
            " Compute the jacobi symbol <code>(a/n)</code>, as described in:\n" +
            " <a href=\"http://nvlpubs.nist.gov/nistpubs/FIPS/NIST.FIPS.186-4.pdf\">Digital signature standard (DSS). FIPS PUB 186-4, National Institute of Standards and\n"
            +
            " Technology (NIST), 2013.</a>, pp. 76-77",
      parameters = {
          @Param(name = "a", allowedTypes = {@ParamType(type = StarlarkInt.class)}),
          @Param(name = "n", allowedTypes = {@ParamType(type = StarlarkInt.class)}),
      })
  public StarlarkInt jacobiNumber(StarlarkInt a, StarlarkInt n) {
    return StarlarkInt.of(jacobi(a.toBigInteger(), n.toBigInteger()));
  }

  private static final int[] JACOBI_TABLE = {0, 1, 0, -1, 0, -1, 0, 1};

  /**
   * The Jacobi symbol (A|B), extended as BouncyCastle's IntegerFunctions.jacobi (MIT licence) was,
   * which later BouncyCastle releases removed along with org.bouncycastle.pqc.legacy.
   */
  static int jacobi(BigInteger A, BigInteger B) {
    BigInteger a;
    BigInteger b;
    BigInteger v;
    long k = 1;
    if (B.signum() == 0) {
      a = A.abs();
      return a.equals(BigInteger.ONE) ? 1 : 0;
    }
    if (!A.testBit(0) && !B.testBit(0)) {
      return 0;
    }
    a = A;
    b = B;
    if (b.signum() == -1) {
      b = b.negate();
      if (a.signum() == -1) {
        k = -1;
      }
    }
    v = BigInteger.ZERO;
    while (!b.testBit(0)) {
      v = v.add(BigInteger.ONE);
      b = b.shiftRight(1);
    }
    if (v.testBit(0)) {
      k = k * JACOBI_TABLE[a.intValue() & 7];
    }
    if (a.signum() < 0) {
      if (b.testBit(1)) {
        k = -k;
      }
      a = a.negate();
    }
    while (a.signum() != 0) {
      v = BigInteger.ZERO;
      while (!a.testBit(0)) {
        v = v.add(BigInteger.ONE);
        a = a.shiftRight(1);
      }
      if (v.testBit(0)) {
        k = k * JACOBI_TABLE[b.intValue() & 7];
      }
      if (a.compareTo(b) < 0) {
        BigInteger x = a;
        a = b;
        b = x;
        if (a.testBit(1) && b.testBit(1)) {
          k = -k;
        }
      }
      a = a.subtract(b);
    }
    return b.equals(BigInteger.ONE) ? (int) k : 0;
  }

  @StarlarkMethod(name = "gcd",
      doc = "greatest common divisor",
      parameters = {
          @Param(name = "a", allowedTypes = {@ParamType(type = StarlarkInt.class)}),
          @Param(name = "b", allowedTypes = {@ParamType(type = StarlarkInt.class)}),
      })
  public StarlarkInt gcd(StarlarkInt a, StarlarkInt b) {
    return StarlarkInt.of(a.toBigInteger().gcd(b.toBigInteger()));
  }

  @StarlarkMethod(name = "lcm",
      doc = "least common multiple",
      parameters = {
          @Param(name = "a", allowedTypes = {@ParamType(type = StarlarkInt.class)}),
          @Param(name = "b", allowedTypes = {@ParamType(type = StarlarkInt.class)}),
      })
  public StarlarkInt lcm(StarlarkInt a, StarlarkInt b) {
    return StarlarkInt.of(NumOpsUtils.lcm(a.toBigInteger(), b.toBigInteger()));
  }

  @StarlarkMethod(name = "bit_length",
      doc = "If x is nonzero, then x.bit_length() is the unique positive " +
            "integer k such that 2**(k-1) <= abs(x) < 2**k. " +
            "" +
            "Equivalently, when abs(x) is small enough to have a correctly " +
            "rounded logarithm, then k = 1 + int(log(abs(x), 2)). " +
            "" +
            "If x is zero, then x.bit_length() returns 0.",
      parameters = {
          @Param(name = "n")
      })
  public StarlarkInt bitLength(StarlarkInt n) {
    return StarlarkInt.of(n.toBigInteger().bitLength());
  }

  private boolean isBigEndian(String order) throws EvalException {
    if (order.equals("big")) {
      return true;
    }
    if (order.equals("little")) {
      return false;
    }
    throw Starlark.errorf("byteorder must be 'little' or 'big'");
  }

  /** The largest blocksize long_to_bytes accepts: the size of the largest int, in bytes. */
  static final int MAX_LONG_TO_BYTES_BLOCKSIZE = IntLimits.MAX_BITS / 8;

  /**
   * Crypto.Util.number.long_to_bytes: big-endian with no leading zero bytes (a single zero byte
   * for 0), then zeros added at the left up to a multiple of blocksize when blocksize is
   * positive. n is an int or a value with __index__ (a Crypto.Math.Numbers.Integer).
   */
  @StarlarkMethod(name = "long_to_bytes", documented = false,
      parameters = {@Param(name = "n"), @Param(name = "blocksize")}, useStarlarkThread = true)
  public StarlarkBytes longToBytes(Object n, Object blocksize, StarlarkThread thread)
      throws EvalException, InterruptedException {
    BigInteger value = indexOf(n, thread, "long_to_bytes", "n");
    if (value.signum() < 0) {
      throw Starlark.errorf("raise ValueError(\"Values must be non-negative\")");
    }
    if (!(blocksize instanceof StarlarkInt)) {
      throw Starlark.errorf("long_to_bytes(blocksize=…) expected `int`; got %s", Starlark.type(blocksize));
    }
    BigInteger sizeValue = ((StarlarkInt) blocksize).toBigInteger();
    if (sizeValue.signum() < 0) {
      throw Starlark.errorf("raise ValueError(\"Values must be non-negative\")");
    }
    if (sizeValue.compareTo(BigInteger.valueOf(MAX_LONG_TO_BYTES_BLOCKSIZE)) > 0) {
      throw Starlark.errorf("long_to_bytes(blocksize=…) expected at most %d; got %s",
          MAX_LONG_TO_BYTES_BLOCKSIZE, sizeValue);
    }
    int size = sizeValue.intValue();
    byte[] minimal = value.signum() == 0 ? new byte[] {0} : BigIntegers.asUnsignedByteArray(value);
    if (size == 0 || minimal.length % size == 0) {
      return StarlarkBytes.immutableOf(minimal);
    }
    byte[] padded = new byte[(minimal.length / size + 1) * size];
    System.arraycopy(minimal, 0, padded, padded.length - minimal.length, minimal.length);
    return StarlarkBytes.immutableOf(padded);
  }

  /** The default of an attribute lookup, returned only when there is no such attribute. */
  static final Object MISSING = new Object();

  /** {@code n} as an int: an int, or the int that a value's __index__ returns. */
  static BigInteger indexOf(Object n, StarlarkThread thread, String function, String parameter)
      throws EvalException, InterruptedException {
    if (n instanceof StarlarkInt) {
      return ((StarlarkInt) n).toBigInteger();
    }
    Object index = Starlark.getattr(thread.mutability(), thread.getSemantics(), n, "__index__", MISSING);
    if (index != MISSING
        && Starlark.call(thread, index, ImmutableList.of(), ImmutableMap.of()) instanceof StarlarkInt result) {
      return result.toBigInteger();
    }
    throw Starlark.errorf("%s(%s=…) expected `int`; got %s", function, parameter, Starlark.type(n));
  }

  @StarlarkMethod(name = "int_to_bytes",
      doc = "Return an array of bytes representing an integer.\n" +
            "\n" +
            "length\n" +
            "  Length of bytes object to use.  An OverflowError is raised if the\n" +
            "  integer is not representable with the given number of bytes.\n" +
            "byteorder\n" +
            "  The byte order used to represent the integer.  If byteorder is 'big',\n" +
            "  the most significant byte is at the beginning of the byte array.  If\n" +
            "  byteorder is 'little', the most significant byte is at the end of the\n" +
            "  byte array.  To request the native byte order of the host system, use\n" +
            "  `sys.byteorder' as the byte order value.\n" +
            "signed\n" +
            "  Determines whether two's complement is used to represent the integer.\n" +
            "  If signed is False and a negative integer is given, an OverflowError\n" +
            "  is raised.\n",
      parameters = {
          @Param(name = "integer"),
          @Param(name = "length"),
          @Param(name = "byteorder"),
          @Param(name = "signed", defaultValue = "False"),
      }, useStarlarkThread = true)
  public StarlarkBytes toBytes(StarlarkInt integer,
      StarlarkInt byteCount,
      String byteorder,
      boolean signed,
      StarlarkThread thread) throws EvalException {
    // if we're trying to pack a very big integer..
    BigInteger value = integer.toBigInteger();
    byte[] bytes;
    int nbytes = byteCount.toInt("toBytes()");
    boolean minimizeLeadingZeroPads = false;
    if (nbytes == 0) {
      minimizeLeadingZeroPads = true;
      nbytes = NumOpsUtils.bytesToPackValueToPrimitive(value);
    }
    try {
      if (MAX_LONG.compareTo(value) > 0) {
        bytes = NumOpsUtils.longlong2byte(
            value.longValueExact(),
            nbytes,
            isBigEndian(byteorder),
            signed);
      } else {
        bytes = NumOpsUtils.bigint2byte(
            value,
            nbytes,
            isBigEndian(byteorder),
            signed);
      }
    } catch (IllegalArgumentException ex) {
      throw new EvalException(
          String.format("ValueError or OverflowError: %s", ex.getMessage()),
          ex.fillInStackTrace());
    }

    //System.out.printf("bytes.length: %d, nbytes: %s, array: %s %n", bytes.length, nbytes, Arrays.toString(bytes));
    if (minimizeLeadingZeroPads) {
      bytes = ByteArrayUtil.lstrip(bytes, new byte[]{0x00});
    }
    return StarlarkBytes.of(thread.mutability(), bytes);
//    return StarlarkBytes.builder(thread).setSequence(bytes).build();
  }

  // this is just like using the struct lib..
  @StarlarkMethod(name = "int_from_bytes",
      doc = "Return the integer represented by the given array of bytes.\n" +
            "\n" +
            "bytes\n" +
            "  Holds the array of bytes to convert.  The argument must either\n" +
            "  support the buffer protocol or be an iterable object producing bytes.\n" +
            "  Bytes and bytearray are examples of built-in objects that support the\n" +
            "  buffer protocol.\n" +
            "byteorder\n" +
            "  The byte order used to represent the integer.  If byteorder is 'big',\n" +
            "  the most significant byte is at the beginning of the byte array.  If\n" +
            "  byteorder is 'little', the most significant byte is at the end of the\n" +
            "  byte array.  To request the native byte order of the host system, use\n" +
            "  `sys.byteorder' as the byte order value.\n" +
            "signed\n" +
            "  Indicates whether two's complement is used to represent the integer.\n",
      parameters = {
          @Param(name = "bytes"),
          @Param(name = "byteorder"),
          @Param(name = "signed", defaultValue = "False"),
      })
  public StarlarkInt fromBytes(StarlarkBytes bytesObj,
      String byteorder,
      boolean signed) throws EvalException {

    byte[] bytes = bytesObj.toByteArray();
    return StarlarkInt.of(NumOpsUtils.bytes2bigint(bytes, isBigEndian(byteorder), signed));
  }

  //mpz_probab_prime_p
  public void isPrime1(StarlarkInt n, StarlarkInt iters) {/* int bitlength, BigInteger e, BigInteger sqrdBound) { */
    // https://github.com/aleaxit/gmpy/blob/master/src/gmpy2_mpz_misc.c#L1370-L1379
    int iterations = Math.min(iters.toIntUnchecked(), 1000);

//    return _fastmath.isPrime(int(N), false_positive_prob, randfunc)
    SecureRandom secureRandom = CryptoServicesRegistrar.getSecureRandom();
    Primes.enhancedMRProbablePrimeTest(n.toBigInteger(), secureRandom, iterations);

    //BigIntegers.createRandomPrime()
  }

  @StarlarkMethod(name = "is_prime", parameters = {
      @Param(name = "n"),
      @Param(name = "false_positive_prob"),
      @Param(name = "randfunc", defaultValue = "None")
  })
  public boolean isPrime(StarlarkInt n, StarlarkFloat falsePositiveProbability, Object randfunc) {
    SecureRandom random = CryptoServicesRegistrar.getSecureRandom();
    if (!Starlark.isNullOrNone(randfunc)) {
      System.err.println("Ignoring randfunc passed into isPrime. Defaulting to SecureRandom");
    }
    int iterations = (int) Math.ceil(-Math.log(falsePositiveProbability.toDouble()) / Math.log(4));
    BigInteger candidate = n.toBigInteger();
    if (candidate.signum() < 1 || candidate.bitLength() < 2) {
      return false;
    }
    //java.lang.IllegalArgumentException: 'candidate' must be non-null and >= 2
    return Primes.isMRProbablePrime(candidate, random, iterations);
  }

//  @StarlarkMethod(name = "get_strong_prime", parameters = {
//        @Param(name = "n"),
//        @Param(name = "e"),
//        @Param(name = "false_positive_prob"),
//        @Param(name = "randfunc", defaultValue = "None")
//  })
//  public StarlarkInt getStrongPrime(StarlarkInt n, StarlarkInt e, StarlarkFloat falsePositiveProbability, Object randfunc) throws EvalException {
//    SecureRandom random = CryptoServicesRegistrar.getSecureRandom();
//    BigInteger modE = e.toBigInteger();
//    BigInteger sqrdBound = BigDecimal.valueOf(falsePositiveProbability.toDouble()).toBigInteger();
//    int certainty = (int) Math.ceil(-Math.log(falsePositiveProbability.toDouble()) / Math.log(4));
//    int bitLength = n.toIntUnchecked();
//    for (int i = 0; i != 5 * bitLength; i++) {
//      BigInteger p = BigIntegers.createRandomPrime(bitLength, certainty, random);
//      if(modE.equals(BigInteger.ZERO)) {
//        return StarlarkInt.of(p);
//      }
//      if (!p.mod(modE).equals(BigInteger.ONE)
//          && p.multiply(p).compareTo(sqrdBound) >= 0
//          && Primes.isMRProbablePrime(p, random, certainty)
//          && modE.gcd(p.subtract(BigInteger.ONE)).equals(BigInteger.ONE)) {
//        return StarlarkInt.of(p);
//      }
//    }
//    throw Starlark.errorf("unable to generate strong prime number");
//  }

}
