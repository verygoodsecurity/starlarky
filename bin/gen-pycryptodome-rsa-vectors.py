#!/usr/bin/env python3
"""Generate the Starlark vector modules used by the ported pycryptodome RSA tests.

Usage: gen-pycryptodome-rsa-vectors.py <pycryptodome checkout> <vendor_tests/Crypto dir>

Input: pycryptodome v3.10.1 (commit 339259c3), test_vectors/pycryptodome_test_vectors/
  Signature/PKCS1-PSS/{SigVerPSS_186-3.rsp,SigGenPSS_186-2.txt,SigGenPSS_186-3.txt}
  Signature/wycheproof/rsa_pss_*_test.json (the files test_pss.py lists)
  Cipher/wycheproof/rsa_oaep_*_test.json   (the files test_pkcs1_oaep.py lists)
Output (data only, no logic):
  Signature/pss_fips_vectors.star, Signature/pss_wycheproof_vectors.star,
  Cipher/pkcs1_oaep_wycheproof_vectors.star
The .rsp/.txt parsing mirrors Crypto.SelfTest.loader._load_tests: blank/comment lines start a new
group, "[...]" lines are separate entries, a "Key = value" line sets an attribute, and the group
counter used in upstream test names ("test_positive_%d") is the index in the resulting list.
"""
import binascii
import json
import os
import re
import sys

WYCHEPROOF_PSS = [
    "rsa_pss_2048_sha1_mgf1_20_test.json", "rsa_pss_2048_sha256_mgf1_0_test.json",
    "rsa_pss_2048_sha256_mgf1_32_test.json", "rsa_pss_2048_sha512_256_mgf1_28_test.json",
    "rsa_pss_2048_sha512_256_mgf1_32_test.json", "rsa_pss_3072_sha256_mgf1_32_test.json",
    "rsa_pss_4096_sha256_mgf1_32_test.json", "rsa_pss_4096_sha512_mgf1_32_test.json",
    "rsa_pss_misc_test.json",
]
# test_pkcs1_oaep.py lists rsa_oaep_4096_sha512_mgf1sha512_test.json twice; the duplicate is kept.
WYCHEPROOF_OAEP = [
    "rsa_oaep_2048_sha1_mgf1sha1_test.json", "rsa_oaep_2048_sha224_mgf1sha1_test.json",
    "rsa_oaep_2048_sha224_mgf1sha224_test.json", "rsa_oaep_2048_sha256_mgf1sha1_test.json",
    "rsa_oaep_2048_sha256_mgf1sha256_test.json", "rsa_oaep_2048_sha384_mgf1sha1_test.json",
    "rsa_oaep_2048_sha384_mgf1sha384_test.json", "rsa_oaep_2048_sha512_mgf1sha1_test.json",
    "rsa_oaep_2048_sha512_mgf1sha512_test.json", "rsa_oaep_3072_sha256_mgf1sha1_test.json",
    "rsa_oaep_3072_sha256_mgf1sha256_test.json", "rsa_oaep_3072_sha512_mgf1sha1_test.json",
    "rsa_oaep_3072_sha512_mgf1sha512_test.json", "rsa_oaep_4096_sha256_mgf1sha1_test.json",
    "rsa_oaep_4096_sha256_mgf1sha256_test.json", "rsa_oaep_4096_sha512_mgf1sha1_test.json",
    "rsa_oaep_4096_sha512_mgf1sha512_test.json", "rsa_oaep_4096_sha512_mgf1sha512_test.json",
    "rsa_oaep_misc_test.json",
]


def load_tests(path):
    """Port of Crypto.SelfTest.loader._load_tests; hex values kept as lowercase hex strings."""
    results, tv, new_group, count = [], None, True, 0
    for line in open(path):
        line = line.strip()
        if line.startswith("#") or not line:
            new_group = True
            continue
        if line.startswith("["):
            if tv is not None:
                results.append(tv)
            tv = None
            results.append(line)
            continue
        if new_group:
            count += 1
            new_group = False
            if tv is not None:
                results.append(tv)
            tv = {}
        m = re.match("([A-Za-z0-9]+) = ?(.*)", line)
        if m:
            token, data = m.group(1).lower(), m.group(2).lower()
            if token in ("shaalg", "result"):
                tv[token] = data
            else:
                if len(data) % 2:
                    data = "0" + data
                binascii.unhexlify(data)
                tv[token] = data
    if tv is not None:
        results.append(tv)
    return results


def py(v):
    return repr(v)


def header(upstream, note):
    return ("# Generated from pycryptodome v3.10.1 (commit 339259c3), test_vectors/pycryptodome_test_vectors/:\n"
            "# %s\n# %s\n"
            "# Command: python3 -I bin/gen-pycryptodome-rsa-vectors.py <pycryptodome-v3.10.1 checkout> "
            "larky/src/test/resources/vendor_tests/Crypto\n"
            "# Do not edit; regenerate. Data only; the logic is in the test_*.star next to it.\n"
            % (upstream, note))


def fips(root, out):
    d = os.path.join(root, "test_vectors/pycryptodome_test_vectors/Signature/PKCS1-PSS")
    lines = [header("Signature/PKCS1-PSS/SigVerPSS_186-3.rsp, SigGenPSS_186-2.txt, SigGenPSS_186-3.txt",
                    "Entries are tuples; hex strings are the upstream values with odd lengths left-padded by a 0.")]
    # Verify: ("n", hex) sets the modulus; ("v", count, shaalg, e, salt, msg, s, result) is a vector.
    lines.append("SIG_VER = [")
    ver = load_tests(os.path.join(d, "SigVerPSS_186-3.rsp"))
    for count, tv in enumerate(ver):
        if isinstance(tv, str):
            continue
        if "n" in tv:
            lines.append("    (%s, %s)," % (py("n"), py(tv["n"])))
            continue
        if "p" in tv:
            continue
        lines.append("    (%s, %d, %s, %s, %s, %s, %s, %s)," % (
            py("v"), count, py(tv["shaalg"]), py(tv["e"]), py(tv["saltval"]),
            py(tv["msg"]), py(tv["s"]), py(tv["result"])))
    lines.append("]\n")
    # Sign: ("n", hex); ("k", e, d) builds the private key; ("v", count, shaalg, salt, msg, s).
    sign = load_tests(os.path.join(d, "SigGenPSS_186-2.txt"))
    sign += load_tests(os.path.join(d, "SigGenPSS_186-3.txt"))
    lines.append("SIG_GEN = [")
    for count, tv in enumerate(sign):
        if isinstance(tv, str):
            continue
        if "n" in tv:
            lines.append("    (%s, %s)," % (py("n"), py(tv["n"])))
            continue
        if "e" in tv:
            lines.append("    (%s, %s, %s)," % (py("k"), py(tv["e"]), py(tv["d"])))
            continue
        lines.append("    (%s, %d, %s, %s, %s, %s)," % (
            py("v"), count, py(tv["shaalg"]), py(tv["saltval"]), py(tv["msg"]), py(tv["s"])))
    lines.append("]")
    open(out, "w").write("\n".join(lines) + "\n")


def wycheproof(root, sub, files, out, key_field, group_fields, test_fields, upstream):
    d = os.path.join(root, "test_vectors/pycryptodome_test_vectors", sub, "wycheproof")
    lines = [header(upstream, "FILES = [(file name, [group, ...])]; group = (settings..., [test, ...]); "
                    "test = (tcId, comment, result, hex fields...). result is the Wycheproof "
                    "'valid'/'invalid'/'acceptable'.")]
    lines.append("FILES = [")
    for name in files:
        tree = json.load(open(os.path.join(d, name)))
        lines.append("    (%s, [" % py(name))
        for g in tree["testGroups"]:
            lines.append("        (%s, [" % ", ".join(py(g[f]) for f in [key_field] + group_fields))
            for t in g["tests"]:
                lines.append("            (%d, %s, %s, %s)," % (
                    t["tcId"], py(t["comment"]), py(t["result"]),
                    ", ".join(py(t.get(f, "")) for f in test_fields)))
            lines.append("        ]),")
        lines.append("    ]),")
    lines.append("]")
    open(out, "w").write("\n".join(lines) + "\n")


def main():
    root, crypto = sys.argv[1], sys.argv[2]
    fips(root, os.path.join(crypto, "Signature/pss_fips_vectors.star"))
    wycheproof(root, "Signature", WYCHEPROOF_PSS, os.path.join(crypto, "Signature/pss_wycheproof_vectors.star"),
               "keyPem", ["sha", "mgf", "mgfSha", "sLen", "type"], ["msg", "sig"],
               "Signature/wycheproof/rsa_pss_*_test.json; group = (keyPem, sha, mgf, mgfSha, sLen, type, tests); "
               "test = (tcId, comment, result, msg, sig)")
    wycheproof(root, "Cipher", WYCHEPROOF_OAEP, os.path.join(crypto, "Cipher/pkcs1_oaep_wycheproof_vectors.star"),
               "privateKeyPem", ["sha", "mgf", "mgfSha"], ["msg", "ct", "label"],
               "Cipher/wycheproof/rsa_oaep_*_test.json; group = (privateKeyPem, sha, mgf, mgfSha, tests); "
               "test = (tcId, comment, result, msg, ct, label)")


main()
