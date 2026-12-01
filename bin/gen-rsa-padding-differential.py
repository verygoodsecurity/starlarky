#!/usr/bin/env python3
"""Record pycryptodome 3.10.1 RSA-PSS / RSA-OAEP outputs as the data module for the differential test.

Usage: <venv with pycryptodome 3.10.1>/bin/python -I bin/gen-rsa-padding-differential.py \
           larky/src/test/resources/vendor_tests/Crypto/rsa_padding_differential_vectors.star

Fixed RSA keys (1024, 1025, 2048, 2049, 3072 bits) are generated from a SHA-256 counter stream, so the
output is reproducible. For each key x hash (SHA1, SHA256, SHA512) it records:
  PSS : salt lengths 0, 16, hash size, max (emLen - hLen - 2): the EMSA-PSS block (pycryptodome's
        Crypto.Signature.pss._EMSA_PSS_ENCODE), the signature made with that salt, and the error text for
        a flipped signature bit, a changed message, a wrong salt length and a truncated signature.
  OAEP: labels b"" and b"label"; messages empty, 20 bytes and the maximum length: the encoded block
        (the ciphertext after the raw private-key operation), the ciphertext made with a fixed seed, and the
        error text for a flipped ciphertext bit, a wrong label and a truncated ciphertext.
Combinations pycryptodome itself rejects (hash too large for the key, message too long) are skipped.
"""
import hashlib
import sys

import Crypto
from Crypto.Hash import SHA1, SHA256, SHA512
from Crypto.Cipher import PKCS1_OAEP
from Crypto.PublicKey import RSA
from Crypto.Signature import pss
from Crypto.Util.number import bytes_to_long, long_to_bytes

assert Crypto.__version__ == "3.10.1", Crypto.__version__

HASHES = {"SHA1": SHA1, "SHA256": SHA256, "SHA512": SHA512}
KEY_BITS = [1024, 1025, 2048, 2049, 3072]


def stream(tag, n):
    out, i = b"", 0
    while len(out) < n:
        out += hashlib.sha256(tag.encode() + i.to_bytes(4, "big")).digest()
        i += 1
    return out[:n]


class Rand:
    def __init__(self, tag):
        self.tag, self.pos = tag, 0

    def __call__(self, n):
        out = stream(self.tag, self.pos + n)[self.pos:]
        self.pos += n
        return out


def err(fn, *a):
    try:
        fn(*a)
    except Exception as e:
        return "%s: %s" % (type(e).__name__, e)
    raise AssertionError("expected failure")


def flip(b):
    return b[:-1] + bytes([b[-1] ^ 1])


def h(x):
    return x.hex()


def main(out):
    keys, pss_cases, pss_bad, oaep_cases, oaep_bad = {}, [], [], [], []
    for bits in KEY_BITS:
        key = RSA.generate(bits, randfunc=Rand("key%d" % bits))
        keys[bits] = key.export_key("PEM").decode()
        k = (key.n.bit_length() + 7) // 8
        em_bits = key.n.bit_length() - 1
        em_len = (em_bits + 7) // 8
        for hname, hm in HASHES.items():
            hl = hm.new().digest_size
            msg = b"differential message %d %s" % (bits, hname.encode())
            hashed = hm.new(msg)
            slens = sorted({0, 16, hl, em_len - hl - 2}) if em_len - hl - 2 >= 0 else []
            for sl in slens:
                if sl < 0 or em_len < hl + sl + 2:
                    continue
                cid = "pss-%d-%s-%d" % (bits, hname, sl)
                salt = stream(cid, sl)
                em = pss._EMSA_PSS_ENCODE(hashed, em_bits, lambda n, s=salt: s, lambda x, y, hm=hm: pss.MGF1(x, y, hm), sl)
                sig = pss.new(key, salt_bytes=sl, rand_func=lambda n, s=salt: s).sign(hashed)
                assert long_to_bytes(pow(bytes_to_long(em), key.d, key.n), k) == sig
                pss.new(key.publickey(), salt_bytes=sl).verify(hashed, sig)
                pss_cases.append(dict(id=cid, key=bits, hash=hname, sLen=sl, msg=h(msg), salt=h(salt), em=h(em), sig=h(sig)))
                pub = pss.new(key.publickey(), salt_bytes=sl)
                other = sl + 1 if em_len >= hl + sl + 3 else sl - 1
                bad = [
                    ("flip_sig", h(msg), h(flip(sig)), sl, err(pub.verify, hashed, flip(sig))),
                    ("wrong_msg", h(msg + b"!"), h(sig), sl, err(pub.verify, hm.new(msg + b"!"), sig)),
                    ("short_sig", h(msg), h(sig[:-1]), sl, err(pub.verify, hashed, sig[:-1])),
                ]
                if other >= 0:
                    bad.append(("wrong_salt_len", h(msg), h(sig), other, err(pss.new(key.publickey(), salt_bytes=other).verify, hashed, sig)))
                for kind, m, s, vsl, text in bad:
                    pss_bad.append(dict(id=cid + "-" + kind, key=bits, hash=hname, sLen=vsl, msg=m, sig=s, error=text, kind=kind))
            max_msg = k - 2 * hl - 2
            if max_msg < 0:
                continue
            for lname, label in (("empty", b""), ("label", b"label")):
                for mname, m in (("empty", b""), ("short", bytes(range(min(20, max_msg)))), ("max", bytes(i % 251 for i in range(max_msg)))):
                    cid = "oaep-%d-%s-%s-%s" % (bits, hname, lname, mname)
                    seed = stream(cid, hl)
                    c = PKCS1_OAEP.new(key.publickey(), hashAlgo=hm, label=label, randfunc=lambda n, s=seed: s).encrypt(m)
                    em = long_to_bytes(pow(bytes_to_long(c), key.d, key.n), k)
                    assert PKCS1_OAEP.new(key, hashAlgo=hm, label=label).decrypt(c) == m
                    oaep_cases.append(dict(id=cid, key=bits, hash=hname, label=h(label), msg=h(m), seed=h(seed), em=h(em), ct=h(c)))
                    dec = PKCS1_OAEP.new(key, hashAlgo=hm, label=label)
                    wrong = PKCS1_OAEP.new(key, hashAlgo=hm, label=label + b"x")
                    for kind, d, cc in (("flip_ct", dec, flip(c)), ("wrong_label", wrong, c), ("short_ct", dec, c[:-1])):
                        oaep_bad.append(dict(id=cid + "-" + kind, key=bits, hash=hname, label=h(label + (b"x" if kind == "wrong_label" else b"")),
                                             ct=h(cc), error=err(d.decrypt, cc), kind=kind))
    with open(out, "w") as f:
        f.write("# Generated with pycryptodome 3.10.1 (pinned upstream, commit 339259c3) by:\n"
                "#   <venv with pycryptodome 3.10.1>/bin/python -I bin/gen-rsa-padding-differential.py "
                "larky/src/test/resources/vendor_tests/Crypto/rsa_padding_differential_vectors.star\n"
                "# Do not edit; regenerate. Data only; the checks are in test_rsa_padding_differential.star.\n")
        for name, val in (("KEYS", keys), ("PSS", pss_cases), ("PSS_BAD", pss_bad), ("OAEP", oaep_cases), ("OAEP_BAD", oaep_bad)):
            if isinstance(val, dict):
                f.write("%s = {\n" % name + "".join("    %r: %r,\n" % kv for kv in val.items()) + "}\n")
            else:
                f.write("%s = [\n" % name + "".join("    %r,\n" % v for v in val) + "]\n")
    print(len(keys), len(pss_cases), len(pss_bad), len(oaep_cases), len(oaep_bad))


main(sys.argv[1])
