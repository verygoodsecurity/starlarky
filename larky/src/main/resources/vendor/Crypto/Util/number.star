#
#   number.py : Number-theoretic functions
#
#  Part of the Python Cryptography Toolkit
#
#  Written by Andrew M. Kuchling, Barry A. Warsaw, and others
#
# ===================================================================
# The contents of this file are dedicated to the public domain.  To
# the extent that dedication to the public domain is not available,
# everyone is granted a worldwide, perpetual, royalty-free,
# non-exclusive license to exercise all rights associated with the
# contents of this file for any purpose whatsoever.
# No rights are reserved.
#
# THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,
# EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF
# MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
# NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS
# BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN
# ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN
# CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
# SOFTWARE.
# ===================================================================
# Ported from pycryptodome 3.10.4 (f8d40a6): lib/Crypto/Util/number.py. See larky/src/main/resources/VENDORED.md.
#
load("@stdlib//binascii", unhexlify="unhexlify", hexlify="hexlify")
load("@stdlib//builtins", "builtins")
load("@stdlib//jcrypto", _JCrypto="jcrypto")
load("@stdlib//larky", "larky")
load("@stdlib//math", math="math")
load("@stdlib//operator", operator="operator")
load("@stdlib//struct", struct="struct")
load("@stdlib//types", "types")

load("@vendor//Crypto/Random", Random="Random")
load("@vendor//Crypto/Util/py3compat", iter_range="iter_range")


pack = struct.pack

# Backward compatibility
_fastmath = None

def ceil_div(n, d):
    """Return ceil(n/d), that is, the smallest integer r such that r*d >= n"""

    if d == 0:
        fail(" ZeroDivisionError()")
    if (n < 0) or (d < 0):
        fail(' ValueError("Non positive values")')
    r, q = divmod(n, d)
    if (n != 0) and (q != 0):
        r += 1
    return r


def size(N):
    """Returns the size of the number N in bits."""
    if N < 0:
        fail('ValueError("Size in bits only available for non-negative numbers")')

    return _JCrypto.Math.bit_length(N)


def getRandomInteger(N, randfunc=None):
    """Return a random number at most N bits long.

    If :data:`randfunc` is omitted, then :meth:`Random.get_random_bytes` is used.

    .. deprecated:: 3.0
        This function is for internal use only and may be renamed or removed in
        the future. Use :func:`Crypto.Random.random.getrandbits` instead.
    """

    if randfunc == None:
        randfunc = Random.get_random_bytes

    S = randfunc(N >> 3)
    odd_bits = N % 8
    if odd_bits != 0:
        rand_bits = ord(randfunc(1)) >> (8 - odd_bits)
        S = struct.pack("B", rand_bits) + S
    value = bytes_to_long(S)
    return value


def getRandomRange(a, b, randfunc=None):
    """Return a random number *n* so that *a <= n < b*.

    If :data:`randfunc` is omitted, then :meth:`Random.get_random_bytes` is used.

    .. deprecated:: 3.0
        This function is for internal use only and may be renamed or removed in
        the future. Use :func:`Crypto.Random.random.randrange` instead.
    """

    range_ = b - a - 1
    bits = size(range_)
    value = getRandomInteger(bits, randfunc)
    for _while_ in larky.while_true():
        if value <= range_:
            break
        value = getRandomInteger(bits, randfunc)
    return a + value


def getRandomNBitInteger(N, randfunc=None):
    """Return a random number with exactly N-bits,
    i.e. a random number between 2**(N-1) and (2**N)-1.

    If :data:`randfunc` is omitted, then :meth:`Random.get_random_bytes` is used.

    .. deprecated:: 3.0
        This function is for internal use only and may be renamed or removed in
        the future.
    """

    value = getRandomInteger(N - 1, randfunc)
    value |= pow(2, (N - 1))  # Ensure high bit is set
    if size(value) < N:
        fail("assert size(value) >= N!")
    return value


def GCD(x, y):
    """Greatest Common Denominator of :data:`x` and :data:`y`."""

    x = abs(x)
    y = abs(y)
    for _while_ in larky.while_true():
        if x <= 0:
            break
        x, y = y % x, x
    return y


def inverse(u, v):
    """The inverse of :data:`u` *mod* :data:`v`."""

    u3, v3 = u, v
    u1, v1 = 1, 0
    for _while_ in larky.while_true():
        if v3 <= 0:
            break
        q = u3 // v3
        u1, v1 = v1, u1 - v1 * q
        u3, v3 = v3, u3 - v3 * q
    for _while_ in larky.while_true():
        if u1 >= 0:
            break
        u1 = u1 + v
    return u1


# Given a number of bits to generate and a random generation function,
# find a prime number of the appropriate size.


def getPrime(N, randfunc=None):
    """Return a random N-bit prime number.

    If randfunc is omitted, then :meth:`Random.get_random_bytes` is used.
    """
    if randfunc == None:
        randfunc = Random.get_random_bytes

    number = getRandomNBitInteger(N, randfunc) | 1
    for _while_ in larky.while_true():
        if not (not isPrime(number, randfunc=randfunc)):
            break
        number = number + 2
    return number


def _rabinMillerTest(n, rounds, randfunc=None):
    """_rabinMillerTest(n:long, rounds:int, randfunc:callable):int
    Tests if n is prime.
    Returns 0 when n is definitely composite.
    Returns 1 when n is probably prime.
    Returns 2 when n is definitely prime.

    If randfunc is omitted, then Random.new().read is used.

    This function is for internal use only and may be renamed or removed in
    the future.
    """
    # check special cases (n==2, n even, n < 2)
    if n < 3 or (n & 1) == 0:
        return n == 2
    # n might be very large so it might be beneficial to precalculate n-1
    n_1 = n - 1
    # determine m and b so that 2**b * m = n - 1 and b maximal
    b = 0
    m = n_1
    for _while_ in larky.while_true():
        if (m & 1) != 0:
            break
        b += 1
        m >>= 1

    tested = []
    # we need to do at most n-2 rounds.
    for i in iter_range(min(rounds, n - 2)):
        # randomly choose a < n and make sure it hasn't been tested yet
        a = getRandomRange(2, n, randfunc)
        for _while_ in larky.while_true():
            if a not in tested:
                break
            a = getRandomRange(2, n, randfunc)
        tested.append(a)
        # do the rabin-miller test
        z = pow(a, m, n)  # (a**m) % n
        if z == 1 or z == n_1:
            continue
        composite = 1
        for r in iter_range(b):
            z = (z * z) % n
            if z == 1:
                return 0
            elif z == n_1:
                composite = 0
                break
        if composite:
            return 0
    return 1


def isPrime(N, false_positive_prob=1e-6, randfunc=None):
    r"""Test if a number *N* is a prime.

    Args:
        false_positive_prob (float):
          The statistical probability for the result not to be actually a
          prime. It defaults to 10\ :sup:`-6`.
          Note that the real probability of a false-positive is far less.
          This is just the mathematically provable limit.
        randfunc (callable):
          A function that takes a parameter *N* and that returns
          a random byte string of such length.
          If omitted, :func:`Crypto.Random.get_random_bytes` is used.

    Return:
        `True` is the input is indeed prime.
    """

    if randfunc == None:
        randfunc = Random.get_random_bytes

    return _JCrypto.Math.is_prime(N, false_positive_prob, None)


# Improved conversion functions contributed by Barry Warsaw, after
# careful benchmarking

def long_to_bytes(n, blocksize=0):
    """Convert a positive integer to a byte string using big endian encoding.

    If :data:`blocksize` is absent or zero, the byte string will
    be of minimal length.

    Otherwise, the length of the byte string is guaranteed to be a multiple
    of :data:`blocksize`. If necessary, zeroes (``\\x00``) are added at the left.

    .. note::
        In Python 3, if you are sure that :data:`n` can fit into
        :data:`blocksize` bytes, you can simply use the native method instead::

            >>> n.to_bytes(blocksize, 'big')

        For instance::

            >>> n = 80
            >>> n.to_bytes(2, 'big')
            b'\\x00P'

        However, and unlike this ``long_to_bytes()`` function,
        an ``OverflowError`` exception is raised if :data:`n` does not fit.
    """

    if operator.lt(n, 0) or operator.lt(blocksize, 0):
        fail('raise ValueError("Values must be non-negative")')

    # uncomment this for the faster native-Java version
    # result = bytearray(
    #     _JCrypto.Math.int_to_bytes(operator.index(n),
    #                                blocksize,
    #                                'big',
    #                                False))
    # if operator.eq(n, 0):
    #     if len(result) == 0:
    #         result = bytearray([0])
    # return result

    result = []

    # Fill the first block independently from the value of n
    bsr = blocksize
    for _while_ in larky.while_true():
        if bsr < 8:
            break
        result.insert(0, pack('>Q', int(n & 0xFFFFFFFFFFFFFFFF)))
        n = n >> 64
        bsr -= 8

    for _while_ in larky.while_true():
        if bsr < 4:
            break
        result.insert(0, pack('>I', int(n & 0xFFFFFFFF)))
        n = n >> 32
        bsr -= 4

    for _while_ in larky.while_true():
        if bsr <= 0:
            break
        result.insert(0, pack('>B', int(n & 0xFF)))
        n = n >> 8
        bsr -= 1

    if operator.eq(n, 0):
        if len(result) == 0:
            bresult = b'\x00'
        else:
            bresult = b''.join(result)
    else:
        # The encoded number may exceed the block size
        for _while_ in larky.while_true():
            if n <= 0:
                break
            result.insert(0, pack('>Q', int(n & 0xFFFFFFFFFFFFFFFF)))
            n = n >> 64

        result[0] = result[0].lstrip(b'\x00')
        bresult = b''.join(result)
        # bresult has minimum length here
        if blocksize > 0:
            target_len = ((len(bresult) - 1) // blocksize + 1) * blocksize
            bresult = b'\x00' * (target_len - len(bresult)) + bresult
    return bresult


def bytes_to_long(s,  byteorder='big', signed=False):
    r"""Convert a byte string to a long integer (big endian).

    In Python 3.2+, use the native method instead::

        >>> int.from_bytes(s, 'big')

    For instance::

        >>> int.from_bytes(b'\x00P', 'big')
        80

    This is (essentially) the inverse of :func:`long_to_bytes`.
    """
    return _JCrypto.Math.int_from_bytes(s, byteorder)


def long2str(n, blocksize=0):
    # warnings.warn("long2str() has been replaced by long_to_bytes()")
    return long_to_bytes(n, blocksize)


def str2long(s):
    # warnings.warn("str2long() has been replaced by bytes_to_long()")
    return bytes_to_long(s)


number = larky.struct(
    ceil_div=ceil_div,
    size=size,
    getRandomInteger=getRandomInteger,
    getRandomRange=getRandomRange,
    getRandomNBitInteger=getRandomNBitInteger,
    GCD=GCD,
    inverse=inverse,
    getPrime=getPrime,
    #getStrongPrime=getStrongPrime,
    isPrime=isPrime,
    long_to_bytes=long_to_bytes,
    bytes_to_long=bytes_to_long,
    long2str=long2str,
    str2long=str2long
)

# Immutable table used for checking primality.
sieve_base = _JCrypto.Math._prime_sieve
