# HMAC with a stock hash module runs in Java; with any other digestmod, in HMAC.star. Both must
# give the same results.
load("@stdlib//larky", larky="larky")
load("@stdlib//unittest", unittest="unittest")
load("@vendor//asserts", asserts="asserts")
load("@vendor//Crypto/Hash/HMAC", HMAC="HMAC")
load("@vendor//Crypto/Hash/MD5", MD5="MD5")
load("@vendor//Crypto/Hash/SHA1", SHA1="SHA1")
load("@vendor//Crypto/Hash/SHA224", SHA224="SHA224")
load("@vendor//Crypto/Hash/SHA256", SHA256="SHA256")
load("@vendor//Crypto/Hash/SHA384", SHA384="SHA384")
load("@vendor//Crypto/Hash/SHA512", SHA512="SHA512")

_MODULES = [MD5, SHA1, SHA224, SHA256, SHA384, SHA512]


def _starlark_path(module):
    # the same algorithm as a plain struct, not a stock module: HMAC.new computes it in Starlark
    return larky.struct(digest_size=module.digest_size, block_size=module.block_size, new=module.new)


def _keys(module):
    return [b"", b"k", b"key" * 7, b"\x01" * module.block_size, b"\x02" * (module.block_size + 1), b"\xff" * 300]


def test_java_and_starlark_paths_agree():
    for module in _MODULES:
        plain = _starlark_path(module)
        for key in _keys(module):
            for msg in [b"", b"abc", b"\x00" * 200, None]:
                java = HMAC.new(key, msg, module)
                star = HMAC.new(key, msg, plain)
                # each path was taken: only HMAC.star's object has the private _inner hash
                asserts.assert_that(hasattr(java, "_inner")).is_false()
                asserts.assert_that(hasattr(star, "_inner")).is_true()
                asserts.assert_that(type(java)).is_equal_to(type(star))
                asserts.assert_that(java.digest_size).is_equal_to(star.digest_size)
                asserts.assert_that(java.digest()).is_equal_to(star.digest())
                asserts.assert_that(java.hexdigest()).is_equal_to(star.hexdigest())
                # update returns the object, digest can be taken again and updates continue
                asserts.assert_that(java.update(b"more").update(b"data").digest()).is_equal_to(
                    star.update(b"more").update(b"data").digest())
                c1, c2 = java.copy(), star.copy()
                c1.update(b"branch")
                c2.update(b"branch")
                asserts.assert_that(c1.digest()).is_equal_to(c2.digest())
                asserts.assert_that(java.digest()).is_equal_to(star.digest())
                java.verify(star.digest())
                java.hexverify(star.hexdigest())
                java.hexverify(bytes(star.hexdigest(), encoding="utf-8"))
                asserts.assert_fails(lambda: java.verify(b"\x00" * java.digest_size), ".*MAC check failed")
                asserts.assert_fails(lambda: star.verify(b"\x00" * star.digest_size), ".*MAC check failed")


def test_stock_modules_match_their_hashes():
    for module in _MODULES:
        h = HMAC.new(b"key", b"", module)
        asserts.assert_that(h.digest_size).is_equal_to(module.digest_size)
        asserts.assert_that(len(h.digest())).is_equal_to(module.digest_size)


def test_stock_modules_keep_their_attributes():
    # each module is a Java object now; scripts see the same module as before
    for module, name, digest_size, block_size in [
        (MD5, "MD5", 16, 64), (SHA1, "SHA1", 20, 64), (SHA224, "SHA224", 28, 64),
        (SHA256, "SHA256", 32, 64), (SHA384, "SHA384", 48, 128), (SHA512, "SHA512", 64, 128)]:
        asserts.assert_that(type(module)).is_equal_to(name)
        asserts.assert_that(module.__name__).is_equal_to(name)
        asserts.assert_that(repr(module)).is_equal_to("<class '%s'>" % name)
        asserts.assert_that(module.digest_size).is_equal_to(digest_size)
        asserts.assert_that(module.block_size).is_equal_to(block_size)
        asserts.assert_that(module.new(b"abc").digest_size).is_equal_to(digest_size)
        asserts.assert_that(hasattr(module, "_pbkdf2_hmac_assist")).is_true()
        asserts.assert_that(hasattr(module, "_larky_stock_hash")).is_false()


def test_default_digestmod_is_md5():
    asserts.assert_that(HMAC.new(b"key", b"msg").digest()).is_equal_to(HMAC.new(b"key", b"msg", MD5).digest())
    asserts.assert_that(HMAC.new(b"key", b"msg").digest()).is_equal_to(HMAC.new(b"key", b"msg", _starlark_path(MD5)).digest())


def test_rfc4231_sha256():
    # RFC 4231 test case 2
    h = HMAC.new(b"Jefe", b"what do ya want for nothing?", SHA256)
    asserts.assert_that(h.hexdigest()).is_equal_to("5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843")


def _strict_digest(module, asked):
    # a custom digest module that raises on any name it does not define
    def _no_attr(name):
        asked.append(name)
        fail("no attribute " + name)
    return larky.mutablestruct(
        digest_size=module.digest_size,
        block_size=module.block_size,
        new=module.new,
        __getattr__=_no_attr,
    )


def test_custom_digest_that_rejects_unknown_attributes():
    for module in [SHA256, SHA1]:
        asked = []
        custom = _strict_digest(module, asked)
        for msg in [b"", b"abc", None]:
            got = HMAC.new(b"key", msg, custom)
            want = HMAC.new(b"key", msg, module)
            asserts.assert_that(got.hexdigest()).is_equal_to(want.hexdigest())
            asserts.assert_that(hasattr(got, "_inner")).is_true()
        asserts.assert_that("_larky_stock_hash" in asked).is_false()


def _testsuite():
    _suite = unittest.TestSuite()
    _suite.addTest(unittest.FunctionTestCase(test_java_and_starlark_paths_agree))
    _suite.addTest(unittest.FunctionTestCase(test_stock_modules_match_their_hashes))
    _suite.addTest(unittest.FunctionTestCase(test_stock_modules_keep_their_attributes))
    _suite.addTest(unittest.FunctionTestCase(test_default_digestmod_is_md5))
    _suite.addTest(unittest.FunctionTestCase(test_rfc4231_sha256))
    _suite.addTest(unittest.FunctionTestCase(test_custom_digest_that_rejects_unknown_attributes))
    return _suite


_runner = unittest.TextTestRunner()
_runner.run(_testsuite())
