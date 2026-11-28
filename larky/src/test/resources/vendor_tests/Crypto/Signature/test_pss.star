load("@stdlib//jcrypto", "jcrypto")
load("@stdlib//unittest", "unittest")
load("@vendor//Crypto/Hash/SHA256", "SHA256")
load("@vendor//Crypto/PublicKey/RSA", "RSA")
load("@vendor//Crypto/Signature/pss", "MGF1", "pss")
load("@vendor//asserts", "asserts")


def test_pss_with_custom_mask_and_salt():
    key = RSA.generate(1024)
    message = SHA256.new(b"message")
    calls = []

    def mask(seed, length):
        calls.append(length)
        return MGF1(seed, length, SHA256)

    def salt(length):
        asserts.eq(length, 16)
        return b"\x42" * length

    block = jcrypto.PublicKey.RSA.pss_encode(message, 1023, salt, mask, 16)
    asserts.eq(block.hex(), (
        "4d5f8a8501e5e09c7e384cde06c8ec9e66719b695b603a4faff32dc1b1dd160a1"
        + "c17e857bf624a34404456e93ad3a4d6d63b5d931b9e02b7488d2d8affcfc53ab"
        + "3c60ceab15977ab86615463234f09086e836fbd90f8c63a018c594a06e9f64ed"
        + "894685e963612c6dfacb867479045c0a4c8a57c1f00de1641fe36e66535ffbc"
    ))
    signer = pss.new(key, salt_bytes=16, mask_func=mask, rand_func=salt)
    verifier = pss.new(key.public_key(), salt_bytes=16, mask_func=mask)
    signature = signer.sign(message)
    verifier.verify(message, signature)
    asserts.eq(calls, [95, 95, 95])
    asserts.assert_fails(
        lambda: verifier.verify(SHA256.new(b"changed"), signature),
        ".*Incorrect signature",
    )


_suite = unittest.TestSuite()
_suite.addTest(unittest.FunctionTestCase(test_pss_with_custom_mask_and_salt))
unittest.TextTestRunner().run(_suite)
