package com.verygood.security.larky.modules.crypto;


import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.flogger.FluentLogger;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.SignatureException;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.RSAPublicKeySpec;
import java.security.spec.RSAKeyGenParameterSpec;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.annotation.Nullable;

import com.verygood.security.larky.modules.crypto.Protocol.KDF.BCryptKDF;
import com.verygood.security.larky.modules.crypto.PublicKey.LarkyDigitalSignatureAlgorithm;
import com.verygood.security.larky.modules.crypto.PublicKey.LarkyEllipticCurveCryptography;
import com.verygood.security.larky.modules.crypto.Util.CryptoUtils;

import net.starlark.java.annot.Param;
import net.starlark.java.annot.ParamType;
import net.starlark.java.annot.StarlarkMethod;
import net.starlark.java.eval.Dict;
import net.starlark.java.eval.EvalException;
import net.starlark.java.eval.IntLimits;
import net.starlark.java.eval.NoneType;
import net.starlark.java.eval.Starlark;
import net.starlark.java.eval.StarlarkBytes;
import net.starlark.java.eval.StarlarkFloat;
import net.starlark.java.eval.StarlarkInt;
import net.starlark.java.eval.StarlarkList;
import net.starlark.java.eval.StarlarkSemantics;
import net.starlark.java.eval.StarlarkThread;
import net.starlark.java.eval.StarlarkValue;
import net.starlark.java.eval.Tuple;

import org.bouncycastle.asn1.ASN1InputStream;
import org.bouncycastle.asn1.ASN1Integer;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.ASN1Sequence;
import org.bouncycastle.asn1.pkcs.RSAPrivateKey;
import org.bouncycastle.asn1.x509.Certificate;
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.crypto.AsymmetricBlockCipher;
import org.bouncycastle.crypto.BufferedBlockCipher;
import org.bouncycastle.crypto.CipherParameters;
import org.bouncycastle.crypto.params.AsymmetricKeyParameter;
import org.bouncycastle.crypto.CryptoException;
import org.bouncycastle.crypto.CryptoServicesRegistrar;
import org.bouncycastle.crypto.DataLengthException;
import org.bouncycastle.crypto.InvalidCipherTextException;
import org.bouncycastle.crypto.engines.AESEngine;
import org.bouncycastle.crypto.engines.RSABlindedEngine;
import org.bouncycastle.crypto.generators.RSAKeyPairGenerator;
import org.bouncycastle.crypto.modes.SICBlockCipher;
import org.bouncycastle.crypto.params.KeyParameter;
import org.bouncycastle.crypto.params.ParametersWithIV;
import org.bouncycastle.crypto.params.RSAKeyGenerationParameters;
import org.bouncycastle.crypto.params.RSAKeyParameters;
import org.bouncycastle.crypto.params.RSAPrivateCrtKeyParameters;
import org.bouncycastle.crypto.util.PrivateKeyFactory;
import org.bouncycastle.crypto.util.PublicKeyFactory;
import org.bouncycastle.jcajce.provider.asymmetric.rsa.BCRSAPrivateCrtKey;
import org.bouncycastle.jcajce.provider.asymmetric.rsa.BCRSAPublicKey;
import org.bouncycastle.jcajce.provider.asymmetric.rsa.KeyFactorySpi;
import org.bouncycastle.jcajce.provider.asymmetric.rsa.RSAUtil;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.openssl.PEMDecryptorProvider;
import org.bouncycastle.openssl.PEMEncryptedKeyPair;
import org.bouncycastle.openssl.PEMException;
import org.bouncycastle.openssl.PEMKeyPair;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter;
import org.bouncycastle.openssl.jcajce.JcePEMDecryptorProviderBuilder;
import org.bouncycastle.pkcs.PKCS8EncryptedPrivateKeyInfo;
import org.bouncycastle.util.BigIntegers;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.VisibleForTesting;
import org.bouncycastle.asn1.ASN1OctetString;


@com.google.errorprone.annotations.Immutable
public class CryptoPublicKeyModule implements StarlarkValue {

  public static final CryptoPublicKeyModule INSTANCE = new CryptoPublicKeyModule();
  private static final FluentLogger logger = FluentLogger.forEnclosingClass();

  @StarlarkMethod(name = "RSA", structField = true)
  public CryptoPublicKeyModule RSA() {
    return CryptoPublicKeyModule.INSTANCE;
  }


  /**
   * pycryptodome's {@code RSA.generate}: FIPS 186-4 B.3.1/B.3.3 probable primes p and q, each
   * above sqrt(2)·2^(size - 1), with gcd(e, p - 1) = gcd(e, q - 1) = 1 and |p - q| > 2^(bits/2 -
   * 100); a modulus of exactly {@code bits} bits; d = e^-1 mod lcm(p - 1, q - 1) with d >=
   * 2^(bits/2); p < q and u = p^-1 mod q.
   *
   * <p>The JDK's SunRsaSign key pair generator follows those rules for an even size of at least
   * 2048 bits and 65537 <= e < 2^256, and Bouncy Castle's for any even size, so this uses the
   * JDK's where it applies and Bouncy Castle's otherwise, then orders the factors as pycryptodome
   * does. Neither follows them at an odd size, which is refused.
   */
  /**
   * The largest modulus {@code generate} makes, the largest size it accepted before it took any even
   * size. Key generation runs in one Java call, which the step limit and deadline cannot interrupt,
   * and its cost grows with about the fourth power of the size.
   */
  static final int MAX_GENERATE_BITS = 4096;

  @StarlarkMethod(name = "generate", parameters = {@Param(name = "bits"), @Param(name = "e")}, useStarlarkThread = true)
  public Dict<String, StarlarkInt> RSA_generate(StarlarkInt bits_, StarlarkInt e_, StarlarkThread thread) throws EvalException {
    BigInteger e = Starlark.isNullOrNone(e_) ? RSAKeyGenParameterSpec.F4 : e_.toBigInteger();
    int bits = bits_.toInt("bits");
    if (bits < 1024) {
      throw Starlark.errorf("ValueError: RSA modulus length must be >= 1024");
    }
    if (bits > MAX_GENERATE_BITS) {
      throw Starlark.errorf("ValueError: RSA modulus length must be <= %d in Larky; received %d", MAX_GENERATE_BITS, bits);
    }
    if (!e.testBit(0) || e.compareTo(BigInteger.valueOf(3)) < 0) {
      throw Starlark.errorf("ValueError: RSA public exponent must be a positive, odd integer larger than 2.");
    }
    if ((bits & 1) != 0) {
      throw Starlark.errorf("ValueError: RSA modulus length must be an even number of bits in Larky; received %d", bits);
    }
    SecureRandom random = CryptoServicesRegistrar.getSecureRandom();
    BigInteger p;
    BigInteger q;
    if (bits >= 2048 && e.compareTo(RSAKeyGenParameterSpec.F4) >= 0 && e.bitLength() < 256) {
      try {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA", "SunRsaSign");
        generator.initialize(new RSAKeyGenParameterSpec(bits, e), random);
        RSAPrivateCrtKey key = (RSAPrivateCrtKey) generator.generateKeyPair().getPrivate();
        p = key.getPrimeP();
        q = key.getPrimeQ();
      } catch (GeneralSecurityException ex) {
        throw Starlark.errorf("RSA key generation failed: %s", ex.getMessage());
      }
    } else {
      RSAKeyPairGenerator generator = new RSAKeyPairGenerator();
      generator.init(new RSAKeyGenerationParameters(e, random, bits, 100));
      RSAPrivateCrtKeyParameters key = (RSAPrivateCrtKeyParameters) generator.generateKeyPair().getPrivate();
      p = key.getP();
      q = key.getQ();
    }
    if (p.compareTo(q) > 0) {
      BigInteger larger = p;
      p = q;
      q = larger;
    }
    BigInteger n = p.multiply(q);
    BigInteger pMinusOne = p.subtract(BigInteger.ONE);
    BigInteger qMinusOne = q.subtract(BigInteger.ONE);
    BigInteger lcm = pMinusOne.divide(pMinusOne.gcd(qMinusOne)).multiply(qMinusOne);
    BigInteger d = e.modInverse(lcm);
    if (n.bitLength() != bits || d.compareTo(BigInteger.ONE.shiftLeft(bits / 2)) < 0) {
      throw Starlark.errorf("RSA key generation failed: the key does not have the requested size");
    }
    return Dict.<String, StarlarkInt>builder()
             .put("n", StarlarkInt.of(n))
             .put("e", StarlarkInt.of(e))
             .put("d", StarlarkInt.of(d))
             .put("p", StarlarkInt.of(p))
             .put("q", StarlarkInt.of(q))
             .put("u", StarlarkInt.of(p.modInverse(q)))
             .build(thread.mutability());
  }


  @StarlarkMethod(
    name = "compute_factors", parameters = {
    @Param(name = "n", allowedTypes = {
      @ParamType(type = StarlarkInt.class),
    }),
    @Param(name = "e", allowedTypes = {
      @ParamType(type = StarlarkInt.class)
    }),
    @Param(name = "d", allowedTypes = {
      @ParamType(type = StarlarkInt.class)
    })
  }
  )
  public Tuple computePrimeFactors(StarlarkInt n, StarlarkInt e, StarlarkInt d) throws EvalException {
    Map.Entry<BigInteger, BigInteger> pq = CryptoUtils.probabilisticPrimeFactorization(
      n.toBigInteger(),
      e.toBigInteger(),
      d.toBigInteger());
    return Tuple.of(StarlarkInt.of(pq.getKey()), StarlarkInt.of(pq.getValue()));
  }

  @StarlarkMethod(
    name = "import_keyDER",
    parameters = {
      @Param(name = "externKey", allowedTypes = {@ParamType(type = StarlarkBytes.class)}),
      @Param(name = "passPhrase", allowedTypes = {
        @ParamType(type = StarlarkBytes.class),
        @ParamType(type = NoneType.class)
      })
    }, useStarlarkThread = true)
  public StarlarkList<StarlarkInt> importKeyDER(StarlarkBytes externKey, Object passPhraseO, StarlarkThread thread) throws EvalException {
    return rsaComponents(decodeScriptKey(externKey, passPhraseO), thread);
  }

  private DecodedRsaKey decodeScriptKey(StarlarkBytes encoded, Object passPhraseO) throws EvalException {
    char[] passphrase = null;
    if (!Starlark.isNullOrNone(passPhraseO)) {
      passphrase = ((StarlarkBytes) passPhraseO).toCharArray(StandardCharsets.ISO_8859_1);
    }

    try {
      return decodeRsaKey(encoded.toByteArray(), passphrase);
    } catch (SignatureException | NoSuchAlgorithmException | IOException e) {
      throw new EvalException("ValueError: " + e.getMessage(), e);
    } catch (RuntimeException e) {
      // never let an internal exception escape to the script
      throw new EvalException("ValueError: RSA key format is not supported", e);
    }
  }

  private static StarlarkList<StarlarkInt> rsaComponents(DecodedRsaKey decoded, StarlarkThread thread) {
    // TODO(mahmoudimus): hack until I get this module to return key pairs
    //  basically, pycrypto needs p mod (q^-1) and discards the crt co-efficient
    //  but we need to be able to re-construct a PEM encoded key, so we will
    //  have to just lop this thing off if it's a private key. ew.
    List<BigInteger> components = decoded.components();
    if (components.size() > 2) {
      components.remove(components.size() - 1); // remove the last item..
    }
    return StarlarkList.copyOf(
      thread.mutability(),
      components.stream().map(StarlarkInt::of).collect(Collectors.toList()));
  }

  private record DecodedRsaKey(List<BigInteger> components, @Nullable RSAPrivateCrtKeyParameters privateKey) {
    private DecodedRsaKey(List<BigInteger> components) {
      this(components, null);
    }
  }

  public List<BigInteger> decodeDERKey(byte[] externKey, char[] passPhrase) throws SignatureException, EvalException, NoSuchAlgorithmException, IOException {
    return decodeRsaKey(externKey, passPhrase).components();
  }

  private DecodedRsaKey decodeRsaKey(byte[] externKey, char[] passPhrase)
      throws SignatureException, EvalException, NoSuchAlgorithmException, IOException {
    List<Throwable> failures = new ArrayList<>();
    List<BigInteger> r;

    if (passPhrase != null) {
      r = _import_pkcs8_encrypted(externKey, passPhrase, failures);
      if (!r.isEmpty()) return new DecodedRsaKey(r);
    }
    // A PKCS#8 PrivateKeyInfo (INTEGER, SEQUENCE, OCTET STRING, ...) matches none of the decoders
    // tried before it below, so trying it first gives the same result without their failures.
    if (passPhrase == null && isPkcs8Shape(externKey)) {
      DecodedRsaKey pkcs8 = importPkcs8(externKey, failures);
      if (pkcs8 != null) return pkcs8;
    }
    // see pycryptodome/RSA.py:_import_keyDER
    r = _importPKCS1Private(externKey, passPhrase, failures);
    if (!r.isEmpty()) return new DecodedRsaKey(r);
    r = _import_pkcs1_public(externKey, passPhrase, failures);
    if (!r.isEmpty()) return new DecodedRsaKey(r);
    r = _import_subjectPublicKeyInfo(externKey, passPhrase, failures);
    if (!r.isEmpty()) return new DecodedRsaKey(r);
    r = _import_x509_cert(externKey, passPhrase, failures);
    if (!r.isEmpty()) return new DecodedRsaKey(r);
    DecodedRsaKey pkcs8 = importPkcs8(externKey, failures);
    if (pkcs8 != null) return pkcs8;


    StringBuilder sb = new StringBuilder();
    Throwable e = null;
    sb.append("ValueError: RSA key format is not supported (");
    sb.append(failures.size());
    sb.append(" failures detected)");
    sb.append(System.lineSeparator());
    for (Throwable z : failures) {
      sb.append(z.getMessage());
      sb.append(System.lineSeparator());
      e = z;
    }
    throw new EvalException(sb.toString(), e);
  }

  @NotNull
  private List<BigInteger> _import_pkcs8_encrypted(byte[] externKey, char[] passPhrase, List<Throwable> failures) {
    List<BigInteger> r = new ArrayList<>();
    // TODO(mahmoudimus): explore if this can be done via PEMParser or MiscPEMGenerator
    PKCS8EncryptedPrivateKeyInfo x;
    try {
      x = new PKCS8EncryptedPrivateKeyInfo(externKey);
      RSAPrivateCrtKey privParams = (RSAPrivateCrtKey) CryptoUtils.loadPrivateKey(x, passPhrase);
      r.addAll(ImmutableList.of(
        privParams.getModulus(),
        privParams.getPublicExponent(),
        privParams.getPrivateExponent(),
        privParams.getPrimeP(),
        privParams.getPrimeQ(),
        privParams.getPrimeP().modInverse(privParams.getPrimeQ()),
        privParams.getCrtCoefficient()));
    } catch (IOException | RuntimeException e) {
      // RuntimeException covers ClassCastException (non-RSA key) and BouncyCastle parse errors
      r.clear();
      failures.add(e);
    }
    return r;
  }

  @Nullable
  /**
   * p^-1 mod q (pycryptodome's u), from the key's CRT coefficient qInv = q^-1 mod p when that is
   * right: q * qInv = 1 + k * p, so p * (-k) = 1 mod q. Several times cheaper than modInverse. Any
   * coefficient that does not check out falls back to BigInteger.modInverse, as before.
   */
  static BigInteger pInverseModQ(BigInteger p, BigInteger q, @Nullable BigInteger qInv) {
    if (qInv != null && qInv.signum() > 0 && p.signum() > 0 && q.signum() > 0) {
      BigInteger[] qr = BigInteger.ONE.subtract(q.multiply(qInv)).divideAndRemainder(p);
      if (qr[1].signum() == 0) {
        BigInteger u = qr[0].mod(q);
        if (p.multiply(u).mod(q).equals(BigInteger.ONE)) {
          return u;
        }
      }
    }
    return p.modInverse(q);
  }

  /** The top-level shape of a PKCS#8 PrivateKeyInfo: version, algorithm, then the key octets. */
  private static boolean isPkcs8Shape(byte[] encoded) {
    try {
      ASN1Sequence seq = ASN1Sequence.getInstance(encoded);
      return seq.size() >= 3 && seq.size() <= 5
          && seq.getObjectAt(0) instanceof ASN1Integer
          && seq.getObjectAt(1) instanceof ASN1Sequence
          && seq.getObjectAt(2) instanceof ASN1OctetString;
    } catch (RuntimeException notDer) {
      return false;
    }
  }

  private DecodedRsaKey importPkcs8(byte[] externKey, List<Throwable> failures) {
    try {
      // is this a possible PKCS#8-encoded key?
      AsymmetricKeyParameter keyParams = PrivateKeyFactory.createKey(externKey);
      if (!(keyParams instanceof RSAPrivateCrtKeyParameters key)) {
        failures.add(new EvalException("No PKCS#8 encoded RSA private key"));
        return null;
      }
      var components = new ArrayList<>(List.of(key.getModulus(), key.getPublicExponent(),
          key.getExponent(), key.getP(), key.getQ(), pInverseModQ(key.getP(), key.getQ(), key.getQInv()),
          key.getQInv()));
      return new DecodedRsaKey(components, key);
    } catch (IOException | RuntimeException e) {
      failures.add(e);
      return null;
    }
  }

  @NotNull
  private List<BigInteger> _import_subjectPublicKeyInfo(byte[] externKey, char[] passPhrase, List<Throwable> failures) throws IOException {
    List<BigInteger> r = new ArrayList<>();
    RSAKeyParameters pubKey;
    try {
      AsymmetricKeyParameter keyParams = PublicKeyFactory.createKey(externKey);
      if (!(keyParams instanceof RSAKeyParameters)) {
        failures.add(new EvalException("No RSA SubjectPublicKeyInfo"));
        return r;
      }
      pubKey = (RSAKeyParameters) keyParams;
    } catch (IOException | RuntimeException e) {
      failures.add(e); // ok so it's not a subject public key info.
      return r;
    }
    r = ImmutableList.of(pubKey.getModulus(), pubKey.getExponent());
    return r;
  }

  @NotNull
  private List<BigInteger> _import_x509_cert(byte[] externKey, char[] passPhrase, List<Throwable> failures) throws IOException {
    List<BigInteger> r = new ArrayList<>();
    RSAPublicKey pubKey;
    Certificate instance;
    //X509EncodedKeySpec spec = new X509EncodedKeySpec(externKey);
    //ASN1InputStream bIn = new ASN1InputStream(new ByteArrayInputStream(spec.getEncoded()));
    try {
      instance = Certificate.getInstance(new ASN1InputStream(externKey).readObject());
      if (instance == null) {
        failures.add(new EvalException("Not an X.509 certificate"));
        return r;
      }
      SubjectPublicKeyInfo pki = instance.getSubjectPublicKeyInfo();
      //SubjectPublicKeyInfo pki = SubjectPublicKeyInfo.getInstance(bIn.readObject());
      ASN1ObjectIdentifier algOid = pki.getAlgorithm().getAlgorithm();
      if (!RSAUtil.isRsaOid(algOid)) {
        failures.add(new EvalException(String.format(
          "Unknown algorithm id: %s, supporting only RSA here", algOid.getId())));
        return r;
      }
      pubKey = (RSAPublicKey) new KeyFactorySpi().generatePublic(pki);
      r.addAll(ImmutableList.of(pubKey.getModulus(), pubKey.getPublicExponent()));
    } catch (IOException | RuntimeException e) {
      r.clear();
      failures.add(e);
    }
    return r;
  }

  @NotNull
  private List<BigInteger> _import_pkcs1_public(byte[] externKey, char[] passPhrase, List<Throwable> failures) {
    List<BigInteger> r = new ArrayList<>();
    try {
      ASN1Sequence sequence = ASN1Sequence.getInstance(externKey);
      org.bouncycastle.asn1.pkcs.RSAPublicKey pubKey = org.bouncycastle.asn1.pkcs.RSAPublicKey.getInstance(sequence);
      //ASN1Integer modulus = ASN1Integer.getInstance(sequence.getObjectAt(0));
      //ASN1Integer exponent = ASN1Integer.getInstance(sequence.getObjectAt(1));
      // TODO(mahmoudimus): do some checks here to see if this is even close
      //  if e <= 1 || e >= modulus, we have something wonky.
      r.addAll(ImmutableList.of(pubKey.getModulus(), pubKey.getPublicExponent()));
    } catch (RuntimeException e) {
      r.clear();
      failures.add(e);
    }
    return r;
  }

  @NotNull
  private List<BigInteger> _importPKCS1Private(byte[] externKey, char[] passPhrase, List<Throwable> failures) {
    List<BigInteger> r = new ArrayList<>();
    try {
      // is it is not, so let's try to see if it is a PKCS#1 encoded key.
      // ok now we try some black magic
      // https://stackoverflow.com/questions/48958304/pkcs1-and-pkcs8-format-for-rsa-private-key great question + answer
      ASN1Sequence sequence = ASN1Sequence.getInstance(externKey);
      // if next element is 0 or 1, it's probably a private key
      Enumeration<?> rator = sequence.getObjects();
      ASN1Integer integer = ASN1Integer.getInstance(rator.nextElement());

      if (!integer.getValue().equals(BigInteger.ONE)
            && !integer.getValue().equals(BigInteger.ZERO)) {
        return r;
      }
      // ok this is a private key
      // ok, RFC says next thing should _NOT_ be a sequence if it is a PKCS#1 encoded
      // key, so let's check
      if (rator.nextElement() instanceof ASN1Sequence) {
        // it is! abort.
        //AlgorithmIdentifier.getInstance(rator.nextElement());
        return r;
      }
      RSAPrivateKey privParams = RSAPrivateKey.getInstance(sequence);
      r.addAll(ImmutableList.of(
        privParams.getModulus(),
        privParams.getPublicExponent(),
        privParams.getPrivateExponent(),
        privParams.getPrime1(),
        privParams.getPrime2(),
        pInverseModQ(privParams.getPrime1(), privParams.getPrime2(), privParams.getCoefficient()),
        privParams.getCoefficient()));
    } catch (RuntimeException e) {
      // not a PKCS#1 RSA private key: malformed/truncated DER, a different structure
      // (e.g. an EC private key), or non-integer fields where integers are expected.
      r.clear();
      failures.add(e);
    }
    return r;
  }

  private KeyPair extractKeyPair(Object pemKeyPairObject, JcaPEMKeyConverter converter, String passPhrase) throws IOException, SignatureException {
    if (pemKeyPairObject instanceof SubjectPublicKeyInfo) {
      throw new SignatureException("Input is an RSA Public Key, but private key is expected");
    }
    if (pemKeyPairObject instanceof PEMEncryptedKeyPair) {
      logger.atInfo().log("Encrypted key - using a provided password");
      PEMDecryptorProvider decProv = new JcePEMDecryptorProviderBuilder().build(passPhrase.toCharArray());
      return converter.getKeyPair(((PEMEncryptedKeyPair) pemKeyPairObject).decryptKeyPair(decProv));
    }
    logger.atInfo().log("Unencrypted key - no password needed");
    return converter.getKeyPair((PEMKeyPair) pemKeyPairObject);
  }

  @StarlarkMethod(
    name = "PKCS8_unwrap", parameters = {
    @Param(name = "binary_key", allowedTypes = {@ParamType(type = StarlarkBytes.class)}),
    @Param(name = "oid", allowedTypes = {@ParamType(type = String.class)}),
    @Param(name = "passphrase", allowedTypes = {
      @ParamType(type = StarlarkBytes.class),
      @ParamType(type = NoneType.class)
    }),
    @Param(name = "protection", allowedTypes = {@ParamType(type = String.class)})
  }, useStarlarkThread = true)
  public Tuple PKCS8_unwrap(StarlarkBytes binaryKey, String oid, Object passphraseO, String protection, StarlarkThread thread) throws EvalException {
    InputStreamReader r = new InputStreamReader(new ByteArrayInputStream(binaryKey.toByteArray()));
    String passphrase = Starlark.isNullOrNone(passphraseO)
        ? null
        : new String(((StarlarkBytes) passphraseO).toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
    KeyPair kp;
    try (PEMParser pemParser = new PEMParser(r)) {
      JcaPEMKeyConverter converter = new JcaPEMKeyConverter();
      Object pemKeyPairObject = pemParser.readObject();
      kp = extractKeyPair(pemKeyPairObject, converter, passphrase);
    } catch (IOException | SignatureException e) {
      throw new EvalException(e.getMessage(), e);
    } catch (RuntimeException e) {
      throw new EvalException("ValueError: unsupported or malformed private key", e);
    }
    String algorithm = kp.getPrivate().getAlgorithm();
    return Tuple.of(
      algorithm,
      StarlarkBytes.of(thread.mutability(), kp.getPrivate().getEncoded())
      //StarlarkBytes.builder(thread).setSequence(kp.getPrivate().getEncoded()).build()
    );
  }

  @StarlarkMethod(
    name = "PEM_decode",
    doc = "Decode a PEM block into binary." +
            "\n" +
            "- pem_data (string):\n" +
            "  The PEM block.\n" +
            "\n" +
            "- passphrase (byte string):\n" +
            "  If given and the PEM block is encrypted,\n" +
            "  the key will be derived from the passphrase.\n",
    parameters = {
      @Param(name = "decodeable", allowedTypes = {@ParamType(type = String.class)}),
      @Param(name = "passphrase", allowedTypes = {
        @ParamType(type = StarlarkBytes.class), @ParamType(type = NoneType.class)}),
    }, useStarlarkThread = true)
  public StarlarkList<?> PEM_decode(String decodable, Object passphrase, StarlarkThread thread) throws EvalException {

    Map<String, byte[]> keyParts;
    try {
      Object pemObj = CryptoUtils.extractPEMObject(decodable.getBytes(StandardCharsets.UTF_8));
      if (pemObj == null) throw Starlark.errorf("Could not extract PEM encoded object!");
      char[] passChars = Starlark.isNullOrNone(passphrase)
                           ? "".toCharArray()
                           : ((StarlarkBytes) passphrase).toCharArray();
      keyParts = PEM_parse(pemObj, passChars);
    } catch (IOException | CryptoException e) {
      throw new EvalException(e.getMessage(), e);
    }

    Dict.Builder<String, Object> rval = Dict.<String, Object>builder()
                                          .put("n", StarlarkInt.of(new BigInteger(keyParts.get("n"))))
                                          .put("e", StarlarkInt.of(new BigInteger(keyParts.get("e"))));

    if (keyParts.containsKey("d")) {
      rval.put("d", StarlarkInt.of(new BigInteger(keyParts.get("d"))))
        .put("p", StarlarkInt.of(new BigInteger(keyParts.get("p"))))
        .put("q", StarlarkInt.of(new BigInteger(keyParts.get("q"))))
        .put("u", StarlarkInt.of(new BigInteger(keyParts.get("u"))));
    }
    return StarlarkList.copyOf(
      thread.mutability(),
      rval.build(thread.mutability()).values());
  }

  private Map<String, byte[]> PEM_parse(Object obj, char[] passChars) throws EvalException, IOException, CryptoException {
    JcaPEMKeyConverter converter = new JcaPEMKeyConverter().setProvider(BouncyCastleProvider.PROVIDER_NAME);
    Map<String, byte[]> returnVal = new HashMap<>();
    // if not encrypted
    if (obj instanceof PEMKeyPair) {
      PEMKeyPair obj_ = (PEMKeyPair) obj;
      KeyPair keyPair = converter.getKeyPair(obj_);
      // TODO what happens if keyPair algorithm is not RSA?
      if (keyPair.getPublic().getAlgorithm().equals("RSA")) {
        RSAPublicKey rsaPublicKey = convertPublicKey(obj_.getPublicKeyInfo());
        BCRSAPrivateCrtKey bcKey = (BCRSAPrivateCrtKey) converter.getPrivateKey(obj_.getPrivateKeyInfo());
        buildPublicParameters(rsaPublicKey, returnVal);
        buildPrivateKeyParameters(bcKey, returnVal);
        return returnVal;
      }
      throw Starlark.errorf("Unknown conversion algorithm for algo: %s", keyPair.getPublic().getAlgorithm());
    } else if (obj instanceof SubjectPublicKeyInfo) {
      RSAPublicKey rsaPublicKey = convertPublicKey((SubjectPublicKeyInfo) obj);
      buildPublicParameters(rsaPublicKey, returnVal);
      return returnVal;
    } else if (obj instanceof X509CertificateHolder) {
      RSAPublicKey rsaPublicKey = convertPublicKey(((X509CertificateHolder) obj).getSubjectPublicKeyInfo());
      buildPublicParameters(rsaPublicKey, returnVal);
      return returnVal;
    }

    // if we are here we are probably looking at a private key
    BCRSAPrivateCrtKey pk = (BCRSAPrivateCrtKey) CryptoUtils.loadPrivateKey(obj, passChars);
    RSAPublicKey publicKey;
    try {
      publicKey = (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(
        new RSAPublicKeySpec(pk.getModulus(), pk.getPublicExponent()));
    } catch (InvalidKeySpecException | NoSuchAlgorithmException e) {
      throw new EvalException(e.getMessage(), e);
    }
    buildPublicParameters(publicKey, returnVal);
    buildPrivateKeyParameters(pk, returnVal);
    return returnVal;
  }

  private void buildPrivateKeyParameters(BCRSAPrivateCrtKey bcKey, Map<String, byte[]> returnVal) {
    returnVal.put("p", bcKey.getPrimeP().toByteArray());
    returnVal.put("q", bcKey.getPrimeQ().toByteArray());
    returnVal.put("u", bcKey.getPrimeP().modInverse(bcKey.getPrimeQ()).toByteArray());
    returnVal.put("crt", bcKey.getCrtCoefficient().toByteArray());
    returnVal.put("d", bcKey.getPrivateExponent().toByteArray());
  }

  private void buildPublicParameters(RSAPublicKey rsaPublicKey, Map<String, byte[]> returnVal) throws PEMException {
    returnVal.put("n", rsaPublicKey.getModulus().toByteArray());
    returnVal.put("e", rsaPublicKey.getPublicExponent().toByteArray());

  }

  private RSAPublicKey convertPublicKey(SubjectPublicKeyInfo pk) throws CryptoException, IOException {
    ASN1ObjectIdentifier algOid = pk.getAlgorithm().getAlgorithm();
    try {
      KeyFactory kf = KeyFactory.getInstance(algOid.getId());

      if (RSAUtil.isRsaOid(algOid)) {
        org.bouncycastle.asn1.pkcs.RSAPublicKey rsa = org.bouncycastle.asn1.pkcs.RSAPublicKey.getInstance(pk.parsePublicKey());
        //RSAPublicKeySpec pubSpec = new RSAPublicKeySpec(rsa.getModulus(), rsa.getPublicExponent());
        BCRSAPublicKey publicKey = (BCRSAPublicKey) new KeyFactorySpi().generatePublic(pk);
        return publicKey;
      }
    } catch (GeneralSecurityException gse) {
      throw new CryptoException(gse.getMessage(), gse);
    }
    throw new CryptoException(
      String.format("Unknown algorithm id: %s, supporting only RSA here", algOid.getId()));
  }

  @StarlarkMethod(
      name = "oaep_encode",
      parameters = {
          @Param(name = "message"), @Param(name = "size"), @Param(name = "hash"),
          @Param(name = "mask"), @Param(name = "label"), @Param(name = "random")
      },
      useStarlarkThread = true)
  public StarlarkBytes oaepEncode(StarlarkBytes message, StarlarkInt size, Object hash,
      Object mask, StarlarkBytes label, Object random, StarlarkThread thread)
      throws EvalException, InterruptedException {
    return RsaPadding.encodeOaep(thread, message, size.toInt("modulus length"), hash, mask,
        label, random);
  }

  @StarlarkMethod(
      name = "oaep_decode",
      parameters = {@Param(name = "block"), @Param(name = "hash"), @Param(name = "mask"),
          @Param(name = "label")},
      useStarlarkThread = true)
  public StarlarkBytes oaepDecode(StarlarkBytes block, Object hash, Object mask,
      StarlarkBytes label, StarlarkThread thread) throws EvalException, InterruptedException {
    return RsaPadding.decodeOaep(thread, block, hash, mask, label);
  }

  @StarlarkMethod(
      name = "mgf1",
      parameters = {@Param(name = "seed"), @Param(name = "length"), @Param(name = "hash")},
      useStarlarkThread = true)
  public StarlarkBytes mgf1(StarlarkBytes seed, StarlarkInt length, Object hash,
      StarlarkThread thread) throws EvalException, InterruptedException {
    int size = Math.max(0, length.toInt("mask length"));
    IntLimits.checkBits(8L * size, "RSA mask");
    int hashSize = ScriptDigest.size(thread, hash, "digest_size");
    if (size == 0) {
      return StarlarkBytes.empty();
    }
    return StarlarkBytes.immutableOf(
        RsaPadding.mgf1(thread, hash, seed.toByteArray(), size, hashSize));
  }

  @StarlarkMethod(
      name = "pss_encode",
      parameters = {@Param(name = "hash"), @Param(name = "bits"), @Param(name = "random"),
          @Param(name = "mask"), @Param(name = "salt_length")},
      useStarlarkThread = true)
  public StarlarkBytes pssEncode(Object hash, StarlarkInt bits, Object random, Object mask,
      StarlarkInt saltLength, StarlarkThread thread) throws EvalException, InterruptedException {
    return RsaPadding.encodePss(thread, hash, bits.toInt("encoding bits"), random, mask,
        saltLength.toInt("salt length"));
  }

  @StarlarkMethod(
      name = "pss_verify",
      parameters = {@Param(name = "hash"), @Param(name = "encoded"), @Param(name = "bits"),
          @Param(name = "mask"), @Param(name = "salt_length")},
      useStarlarkThread = true)
  public NoneType pssVerify(Object hash, StarlarkBytes encoded, StarlarkInt bits, Object mask,
      StarlarkInt saltLength, StarlarkThread thread) throws EvalException, InterruptedException {
    RsaPadding.verifyPss(thread, hash, encoded, bits.toInt("encoding bits"), mask,
        saltLength.toInt("salt length"));
    return Starlark.NONE;
  }

  public NoneType validateRsaKey(Dict<?, ?> key) throws EvalException, InterruptedException {
    return validateRsaKeyWithOptions(key, true);
  }

  // Crypto.PublicKey.RSA's keys. cls is RSA.RsaKey, which scripts see as a key's __class__, and
  // exporter the Starlark function behind export_key(key, format, passphrase, pkcs, protection,
  // randfunc).

  @StarlarkMethod(name = "new_key", documented = false,
      parameters = {@Param(name = "cls"), @Param(name = "exporter"), @Param(name = "components")},
      useStarlarkThread = true)
  public LarkyRsaKey newKey(Object cls, Object exporter, Dict<?, ?> components, StarlarkThread thread)
      throws EvalException, InterruptedException {
    // _RsaKey(**kwargs): any subset of the components, unchecked
    for (Object name : components.keySet()) {
      if (!(name instanceof String s) || !LarkyRsaKey.isComponent(s)) {
        throw Starlark.errorf("ValueError: Some RSA components are missing");
      }
    }
    BigInteger[] values = new BigInteger[LarkyRsaKey.COMPONENTS.size()];
    int count = 0;
    for (int i = 0; i < values.length; i++) {
      Object value = components.get(LarkyRsaKey.COMPONENTS.get(i));
      if (value != null) {
        values[i] = componentValue(value, thread);
        count++;
      }
    }
    if (values[0] == null || values[1] == null) {
      throw Starlark.errorf("AttributeError: '_RsaKey' object has no attribute '_%s'", values[0] == null ? "n" : "e");
    }
    if (count == values.length) {
      checkCrtModuli(values);
    }
    return key(cls, exporter, thread, values, null, null);
  }

  @StarlarkMethod(name = "construct_key", documented = false,
      parameters = {@Param(name = "cls"), @Param(name = "exporter"), @Param(name = "rsa_components"),
          @Param(name = "consistency_check"), @Param(name = "check_primality")},
      useStarlarkThread = true)
  public LarkyRsaKey constructKey(Object cls, Object exporter, Object rsaComponents,
      boolean consistencyCheck, boolean checkPrimality, StarlarkThread thread)
      throws EvalException, InterruptedException {
    // construct(rsa_components): up to six components, in the order n, e, d, p, q, u
    BigInteger[] values = new BigInteger[LarkyRsaKey.COMPONENTS.size()];
    int count = 0;
    for (Object value : Starlark.toIterable(rsaComponents)) {
      if (count == values.length) {
        break;
      }
      values[count++] = componentValue(value, thread);
    }
    return construct(cls, exporter, thread, values, count, null, consistencyCheck, checkPrimality);
  }

  @StarlarkMethod(name = "import_der_key", documented = false,
      parameters = {@Param(name = "cls"), @Param(name = "exporter"),
          @Param(name = "encoded", allowedTypes = {@ParamType(type = StarlarkBytes.class)}),
          @Param(name = "passphrase", allowedTypes = {@ParamType(type = StarlarkBytes.class), @ParamType(type = NoneType.class)}),
          @Param(name = "check_primality")},
      useStarlarkThread = true)
  public LarkyRsaKey importDerKey(Object cls, Object exporter, StarlarkBytes encoded, Object passphrase,
      boolean checkPrimality, StarlarkThread thread)
      throws EvalException, InterruptedException {
    DecodedRsaKey decoded = decodeScriptKey(encoded, passphrase);
    List<BigInteger> parts = decoded.components();
    // a private key's list ends with the key file's q^-1 mod p, after pycryptodome's six
    BigInteger qInv = parts.size() > 6 ? parts.get(6) : null;
    BigInteger[] values = new BigInteger[LarkyRsaKey.COMPONENTS.size()];
    int count = Math.min(parts.size(), values.length);
    for (int i = 0; i < count; i++) {
      values[i] = parts.get(i);
    }
    return construct(cls, exporter, thread, values, count, qInv, true, checkPrimality);
  }

  private LarkyRsaKey construct(Object cls, Object exporter, StarlarkThread thread,
      BigInteger[] values, int count, @Nullable BigInteger qInv, boolean consistencyCheck,
      boolean checkPrimality) throws EvalException, InterruptedException {
    if (count < 2) {
      throw Starlark.errorf("AttributeError: 'InputComps' object has no attribute '%s'", count == 0 ? "n" : "e");
    }
    if (count == 2) {
      if (consistencyCheck) {
        validateComponents(values[0], values[1], null, null, null, null, checkPrimality);
      }
      return key(cls, exporter, thread, values, null, null);
    }
    BigInteger n = values[0];
    BigInteger e = values[1];
    BigInteger d = values[2];
    if (count < 5) {
      // no q: recover p and q from n, e and d
      Map.Entry<BigInteger, BigInteger> pq = CryptoUtils.probabilisticPrimeFactorization(n, e, d);
      values[3] = pq.getKey();
      values[4] = pq.getValue();
    }
    if (count < 6) {
      values[5] = integerInverse(values[3], values[4]);
    }
    // _RsaKey computes d mod (p - 1) and d mod (q - 1) before construct() checks the key
    checkCrtModuli(values);
    BigInteger[] crtExponents = consistencyCheck
        ? validateComponents(n, e, d, values[3], values[4], values[5], checkPrimality) : null;
    return key(cls, exporter, thread, values, crtExponents, qInv);
  }

  /** _RsaKey's d % (p - 1) and d % (q - 1) when it has all six components. */
  private static void checkCrtModuli(BigInteger[] v) throws EvalException {
    if (v[3].equals(BigInteger.ONE) || v[4].equals(BigInteger.ONE)) {
      throw Starlark.errorf("integer modulo by zero");
    }
  }

  /**
   * A key of these components. {@code crtExponents} (d mod (p - 1) and d mod (q - 1)) is set when
   * they passed the consistency checks, so that the key's private operation can use CRT
   * parameters computed once.
   */
  private static LarkyRsaKey key(Object cls, Object exporter, StarlarkThread thread,
      BigInteger[] v, @Nullable BigInteger[] crtExponents, @Nullable BigInteger qInv) {
    RSAPrivateCrtKeyParameters crt = null;
    if (crtExponents != null) {
      try {
        crt = crtParameters(v[0], v[1], v[2], v[3], v[4], crtExponents[0], crtExponents[1], qInv);
      } catch (ArithmeticException | IllegalArgumentException notInvertible) {
        // the private operation computes them, and fails, as for an unchecked key
      }
    }
    return new LarkyRsaKey(cls, exporter, thread.mutability(), v[0], v[1], v[2], v[3], v[4], v[5], crt);
  }

  /**
   * A component as Crypto.Math.Numbers.Integer(value) holds it and int() reads it: an Integer's
   * value, and an int, bool or numeric string as int() converts it; a float fails.
   */
  private static BigInteger componentValue(Object value, StarlarkThread thread)
      throws EvalException, InterruptedException {
    if (value instanceof StarlarkInt i) {
      return i.toBigInteger();
    }
    if (value instanceof StarlarkFloat) {
      throw Starlark.errorf("ValueError(\"A floating point type is not a natural number\")");
    }
    Object wrapped = Starlark.getattr(thread.mutability(), thread.getSemantics(), value, "_value",
        CryptoMathModule.MISSING);
    if (wrapped != CryptoMathModule.MISSING) {
      value = wrapped;
    }
    Object converted = Starlark.call(thread, Starlark.UNIVERSE.get("int"), ImmutableList.of(value), ImmutableMap.of());
    return ((StarlarkInt) converted).toBigInteger();
  }

  /** Crypto.Math.Numbers.Integer(value).inverse(modulus), with its errors. */
  static BigInteger integerInverse(BigInteger value, BigInteger modulus) throws EvalException {
    if (modulus.signum() == 0) {
      throw Starlark.errorf("ZeroDivisionError: Modulus cannot be zero");
    }
    if (modulus.signum() < 0) {
      throw Starlark.errorf("ValueError: Modulus cannot be negative");
    }
    // the extended Euclidean algorithm with floor division, as Integer.inplace_inverse runs it
    BigInteger rP = value;
    BigInteger rN = modulus;
    BigInteger sP = BigInteger.ONE;
    BigInteger sN = BigInteger.ZERO;
    while (rN.signum() > 0) {
      BigInteger[] qr = rP.divideAndRemainder(rN);
      BigInteger quotient = qr[1].signum() < 0 ? qr[0].subtract(BigInteger.ONE) : qr[0];
      BigInteger nextR = rP.subtract(quotient.multiply(rN));
      rP = rN;
      rN = nextR;
      BigInteger nextS = sP.subtract(quotient.multiply(sN));
      sP = sN;
      sN = nextS;
    }
    if (!rP.equals(BigInteger.ONE)) {
      throw Starlark.errorf("ValueError: No inverse value can be computed: \"%s", rP);
    }
    return sP.signum() < 0 ? sP.add(modulus.multiply(sP.negate().subtract(BigInteger.ONE).divide(modulus).add(BigInteger.ONE))) : sP;
  }

  @StarlarkMethod(name = "validate_key", parameters = {
      @Param(name = "key"),
      @Param(name = "check_primality", named = true, positional = false, defaultValue = "True")})
  public NoneType validateRsaKeyWithOptions(Dict<?, ?> key, boolean checkPrimality)
      throws EvalException, InterruptedException {
    var components = Dict.cast(key, String.class, StarlarkInt.class, "RSA key");
    validateComponents(rsaComponent(components, "n"), rsaComponent(components, "e"),
        optionalComponent(components, "d"), optionalComponent(components, "p"),
        optionalComponent(components, "q"), optionalComponent(components, "u"), checkPrimality);
    return Starlark.NONE;
  }

  @Nullable
  private static BigInteger optionalComponent(Dict<String, StarlarkInt> key, String name) {
    StarlarkInt value = key.get(name);
    return value == null ? null : value.toBigInteger();
  }

  private static BigInteger requiredComponent(@Nullable BigInteger value, String name)
      throws EvalException {
    if (value == null) {
      throw Starlark.errorf("ValueError: Missing RSA component %s", name);
    }
    return value;
  }

  /**
   * pycryptodome's construct() consistency checks, in its order and with its errors. A public key
   * (no d) is checked up to the modulus. Returns d mod (p - 1) and d mod (q - 1) for a private key,
   * which the checks compute, and null for a public key.
   */
  @Nullable
  static BigInteger[] validateComponents(BigInteger n, BigInteger e, @Nullable BigInteger d,
      @Nullable BigInteger pi, @Nullable BigInteger qi, @Nullable BigInteger ui, boolean checkPrimality)
      throws EvalException, InterruptedException {
    if (e.compareTo(BigInteger.ONE) <= 0 || e.compareTo(n) >= 0) {
      throw Starlark.errorf("ValueError: Invalid RSA public exponent");
    }
    if (!n.gcd(e).equals(BigInteger.ONE)) {
      throw Starlark.errorf("ValueError: RSA public exponent is not coprime to modulus");
    }
    if (!n.testBit(0)) {
      throw Starlark.errorf("ValueError: RSA modulus is not odd");
    }
    if (d == null) {
      return null;
    }
    if (d.compareTo(BigInteger.ONE) <= 0 || d.compareTo(n) >= 0) {
      throw Starlark.errorf("ValueError: Invalid RSA private exponent");
    }
    // When n == p * q, gcd(n, d) == 1 exactly when gcd(p, d) == 1 and gcd(q, d) == 1 (a prime
    // dividing p * q divides p or q), which is cheaper. Same check, same place, same error. n is
    // odd (checked above), so p and q are odd, and when they are positive the safegcd coprimality
    // test of Bouncy Castle answers gcd(m, d) == 1 in constant time, faster than BigInteger.gcd.
    boolean coprime;
    if (pi != null && qi != null && pi.signum() > 0 && qi.signum() > 0 && pi.multiply(qi).equals(n)) {
      coprime = BigIntegers.modOddIsCoprime(pi, d) && BigIntegers.modOddIsCoprime(qi, d);
    } else if (pi != null && qi != null && pi.multiply(qi).equals(n)) {
      coprime = pi.gcd(d).equals(BigInteger.ONE) && qi.gcd(d).equals(BigInteger.ONE);
    } else {
      coprime = n.gcd(d).equals(BigInteger.ONE);
    }
    if (!coprime) {
      throw Starlark.errorf("ValueError: RSA private exponent is not coprime to modulus");
    }
    BigInteger p = requiredComponent(pi, "p");
    BigInteger q = requiredComponent(qi, "q");
    checkRsaFactors(n, p, q);
    IntLimits.checkModPow(d, n);
    if (checkPrimality) {
      checkRsaPrime(p, "p");
      checkRsaPrime(q, "q");
    }
    BigInteger pMinusOne = p.subtract(BigInteger.ONE);
    BigInteger qMinusOne = q.subtract(BigInteger.ONE);
    // e * d == 1 mod lcm(p - 1, q - 1) exactly when it holds mod p - 1 and mod q - 1: a number
    // is a multiple of the lcm iff it is a multiple of both. n is odd (checked above), so p and q
    // are odd and both moduli are at least 2. This avoids the gcd the lcm needs. e * d and
    // e * (d mod (p - 1)) are equal mod p - 1, and d mod (p - 1) is the key's CRT exponent.
    BigInteger dp = d.mod(pMinusOne);
    BigInteger dq = d.mod(qMinusOne);
    if (!e.multiply(dp).mod(pMinusOne).equals(BigInteger.ONE)
        || !e.multiply(dq).mod(qMinusOne).equals(BigInteger.ONE)) {
      throw Starlark.errorf("ValueError: Invalid RSA condition");
    }
    BigInteger u = requiredComponent(ui, "u");
    if (u.compareTo(BigInteger.ONE) <= 0 || u.compareTo(q) >= 0) {
      throw Starlark.errorf("ValueError: Invalid RSA component u");
    }
    if (!p.multiply(u).mod(q).equals(BigInteger.ONE)) {
      throw Starlark.errorf("ValueError: Invalid RSA component u with p");
    }
    return new BigInteger[] {dp, dq};
  }

  @StarlarkMethod(name = "private_operation", parameters = {@Param(name = "key"), @Param(name = "ciphertext")})
  public StarlarkInt rsaPrivateOperation(Dict<?, ?> key, StarlarkInt ciphertext)
      throws EvalException {
    var components = Dict.cast(key, String.class, StarlarkInt.class, "RSA key");
    BigInteger n = rsaComponent(components, "n");
    BigInteger e = rsaComponent(components, "e");
    BigInteger d = rsaComponent(components, "d");
    boolean hasFactors = components.containsKey("p") || components.containsKey("q");
    BigInteger p = null;
    BigInteger q = null;
    BigInteger input = ciphertext.toBigInteger();
    if (hasFactors) {
      checkCiphertext(input, n, e, d);
      p = rsaComponent(components, "p");
      q = rsaComponent(components, "q");
    }
    return StarlarkInt.of(privateOperation(n, e, d, p, q, input, null));
  }

  private static void checkCiphertext(BigInteger input, BigInteger n, BigInteger e, BigInteger d)
      throws EvalException {
    if (input.signum() < 0 || input.compareTo(n) >= 0) {
      throw Starlark.errorf("ValueError: Ciphertext too large");
    }
    if (e.signum() <= 0 || d.signum() <= 0) {
      throw Starlark.errorf("ValueError: Invalid RSA exponent");
    }
    IntLimits.checkModPow(e, n);
    IntLimits.checkModPow(d, n);
  }

  /**
   * The RSA private operation, input^d mod n, blinded and checked with e by RSABlindedEngine on CRT
   * parameters (see {@link #privateParameters}). {@code prepared} holds the CRT parameters of a key
   * that passed the consistency checks (so p * q == n) and that cannot change, which are otherwise
   * computed here.
   */
  static BigInteger privateOperation(BigInteger n, BigInteger e, BigInteger d, @Nullable BigInteger p,
      @Nullable BigInteger q, BigInteger input, @Nullable RSAPrivateCrtKeyParameters prepared)
      throws EvalException {
    checkCiphertext(input, n, e, d);
    try {
      RSAPrivateCrtKeyParameters parameters = privateParameters(n, e, d, p, q, prepared);
      return new BigInteger(1, decryptRsaBlock(parameters, BigIntegers.asUnsignedByteArray(input)));
    } catch (IllegalStateException e1) {
      throw Starlark.errorf("ValueError: Fault detected in RSA decryption");
    } catch (ArithmeticException | IllegalArgumentException | DataLengthException
        | InvalidCipherTextException e1) {
      throw Starlark.errorf("ValueError: Invalid RSA key or ciphertext");
    }
  }

  /**
   * The parameters of a private operation. Bouncy Castle's RSABlindedEngine blinds the operation,
   * and checks its result with e, only for CRT parameters; with plain (n, d) it computes input^d mod
   * n unblinded. So a key given without p and q gets them recovered from n, e and d, as construct()
   * recovers them, and as pycryptodome's construct() does for an (n, e, d) key.
   */
  static RSAPrivateCrtKeyParameters privateParameters(BigInteger n, BigInteger e, BigInteger d,
      @Nullable BigInteger p, @Nullable BigInteger q, @Nullable RSAPrivateCrtKeyParameters prepared)
      throws EvalException {
    if (p != null && q != null) {
      if (prepared != null) {
        return prepared;
      }
      checkRsaFactors(n, p, q);
      return crtParameters(n, e, d, p, q, null);
    }
    Map.Entry<BigInteger, BigInteger> pq = CryptoUtils.probabilisticPrimeFactorization(n, e, d);
    return crtParameters(n, e, d, pq.getKey(), pq.getValue(), null);
  }

  /**
   * The CRT parameters of d, p and q: d mod (p - 1), d mod (q - 1) and q^-1 mod p. {@code qInv} is
   * a candidate for the last one (a key file's coefficient), used when it is that value.
   */
  static RSAPrivateCrtKeyParameters crtParameters(BigInteger n, BigInteger e, BigInteger d,
      BigInteger p, BigInteger q, @Nullable BigInteger qInv) {
    return crtParameters(n, e, d, p, q,
        d.mod(p.subtract(BigInteger.ONE)), d.mod(q.subtract(BigInteger.ONE)), qInv);
  }

  /** As above, with d mod (p - 1) and d mod (q - 1) already computed. */
  static RSAPrivateCrtKeyParameters crtParameters(BigInteger n, BigInteger e, BigInteger d,
      BigInteger p, BigInteger q, BigInteger dp, BigInteger dq, @Nullable BigInteger qInv) {
    BigInteger coefficient = qInv != null && qInv.signum() > 0 && qInv.compareTo(p) < 0
        && q.multiply(qInv).mod(p).equals(BigInteger.ONE) ? qInv : q.modInverse(p);
    return new RSAPrivateCrtKeyParameters(n, e, d, p, q, dp, dq, coefficient);
  }

  /** The RSA public operation on {@code value}, as Crypto.PublicKey.RSA's _encrypt did it. */
  static BigInteger encryptRaw(BigInteger n, BigInteger e, BigInteger value) throws EvalException {
    byte[] block = value.signum() == 0 ? new byte[] {0} : BigIntegers.asUnsignedByteArray(value);
    var engine = new RSABlindedEngine();
    try {
      engine.init(true, new RSAKeyParameters(false, n, e));
      return new BigInteger(1, engine.processBlock(block, 0, block.length));
    } catch (DataLengthException e1) {
      throw new EvalException("ValueError: " + e1.getMessage(), e1);
    }
  }

  private static BigInteger rsaComponent(Dict<String, StarlarkInt> key, String name)
      throws EvalException {
    StarlarkInt value = key.get(name);
    if (value == null) {
      throw Starlark.errorf("ValueError: Missing RSA component %s", name);
    }
    return value.toBigInteger();
  }

  private static void checkRsaFactors(BigInteger n, BigInteger p, BigInteger q)
      throws EvalException {
    if (p.compareTo(BigInteger.ONE) <= 0 || q.compareTo(BigInteger.ONE) <= 0
        || p.compareTo(n) >= 0 || q.compareTo(n) >= 0 || !p.multiply(q).equals(n)) {
      throw Starlark.errorf("ValueError: RSA factors do not match modulus");
    }
  }

  private static void checkRsaPrime(BigInteger factor, String name)
      throws EvalException, InterruptedException {
    if (Thread.currentThread().isInterrupted()) {
      throw new InterruptedException();
    }
    // pycryptodome's construct() checks each factor with test_probable_prime
    if (!Primality.isProbablePrime(factor, CryptoServicesRegistrar.getSecureRandom())) {
      throw Starlark.errorf("ValueError: RSA factor %s is composite", name);
    }
  }

  @StarlarkMethod(
    name = "decrypt",
    parameters = {
      @Param(name = "rsaObj", allowedTypes = {@ParamType(type = Dict.class)}),
      @Param(name = "ciphertext")
    },
    useStarlarkThread = true
  )
  public StarlarkBytes RSADecrypt(Dict<String, StarlarkInt> finalRsaObj, StarlarkBytes cT, StarlarkThread thread) throws EvalException {
    byte[] cipherText = cT.toByteArray();
    byte[] bytes;
    try {
      bytes = RSA_decrypt(finalRsaObj, cipherText);
    } catch (DataLengthException | InvalidCipherTextException e) {
      throw new EvalException("ValueError: " + e.getMessage(), e);
    } catch (IllegalStateException e) {
      throw Starlark.errorf("ValueError: Fault detected in RSA decryption");
    } catch (ArithmeticException | IllegalArgumentException e) {
      throw Starlark.errorf("ValueError: Invalid RSA key or ciphertext");
    }
    return StarlarkBytes.of(thread.mutability(), bytes);
//    return StarlarkBytes.builder(thread).setSequence(bytes).build();
  }

  @VisibleForTesting
  byte[] RSA_decrypt(Dict<String, StarlarkInt> finalRsaObj, byte[] cipherText)
      throws InvalidCipherTextException, EvalException {
    // blinded, as privateOperation is: e is needed to recover p and q when they are absent
    if (!finalRsaObj.containsKey("e")) {
      throw Starlark.errorf("ValueError: RSA decrypt needs the public exponent e to blind the private"
          + " operation: pass dict(n=..., e=..., d=...), as an RSA key holds them");
    }
    BigInteger n = rsaComponent(finalRsaObj, "n");
    BigInteger e = rsaComponent(finalRsaObj, "e");
    BigInteger d = rsaComponent(finalRsaObj, "d");
    IntLimits.checkModPow(e, n);
    IntLimits.checkModPow(d, n);
    BigInteger p = finalRsaObj.containsKey("p") ? rsaComponent(finalRsaObj, "p") : null;
    BigInteger q = finalRsaObj.containsKey("q") ? rsaComponent(finalRsaObj, "q") : null;
    return decryptRsaBlock(privateParameters(n, e, d, p, q, null), cipherText);
  }

  private static byte[] decryptRsaBlock(RSAKeyParameters key, byte[] ciphertext)
      throws InvalidCipherTextException {
    var engine = new RSABlindedEngine();
    engine.init(false, key);
    return engine.processBlock(ciphertext, 0, ciphertext.length);
  }

  @StarlarkMethod(
    name = "encrypt",
    parameters = {
      @Param(name = "rsaObj", allowedTypes = {@ParamType(type = Dict.class)}),
      @Param(name = "plaintext")
    },
    useStarlarkThread = true
  )
  public StarlarkBytes RSAEncrypt(Dict<String, StarlarkInt> finalRsaObj, StarlarkBytes pT, StarlarkThread thread) throws EvalException {
    byte[] plainText = pT.toByteArray();
    byte[] bytes;
    try {
      bytes = RSA_encrypt(finalRsaObj, plainText);
    } catch (DataLengthException | InvalidCipherTextException e) {
      throw new EvalException("ValueError: " + e.getMessage(), e);
    }
    return StarlarkBytes.of(thread.mutability(), bytes);
//    return StarlarkBytes.builder(thread).setSequence(bytes).build();
  }

  @VisibleForTesting
  byte[] RSA_encrypt(Dict<String, StarlarkInt> finalRsaObj, byte[] plainText) throws InvalidCipherTextException {
    RSAKeyParameters pubParams = new RSAKeyParameters(
      false,
      finalRsaObj.get("n").toBigInteger(),
      finalRsaObj.get("e").toBigInteger());
    AsymmetricBlockCipher rsaEngine = new RSABlindedEngine();

    rsaEngine.init(true, pubParams);
    byte[] bytes;
    bytes = rsaEngine.processBlock(plainText, 0, plainText.length);
    return bytes;
  }


  @StarlarkMethod(
    name = "decrypt_openssh_key", parameters = {
    @Param(name = "encrypted", allowedTypes = {@ParamType(type = StarlarkBytes.class)}),
    @Param(name = "password", allowedTypes = {@ParamType(type = StarlarkBytes.class)}),
    @Param(name = "salt", allowedTypes = {@ParamType(type = StarlarkBytes.class)}),
  }, useStarlarkThread = true)
  public StarlarkBytes decryptOpenSSHKey(
    StarlarkBytes encrypted, StarlarkBytes password, StarlarkBytes salt, StarlarkThread thread) throws EvalException {
    if (password.size() == 0) {
      throw Starlark.errorf("Password cannot have size 0 when decrypting an SSH key!");
    }
    byte[] passInBytes = password.toByteArray();
    // We need 32+16 = 48 bytes, therefore 2 bcrypt outputs are sufficient
    byte[] key;
    try {
      // 16 rounds
      key = BCryptKDF.bcrypt_pbkdf(passInBytes, salt.toByteArray(), 48, 16);
    } catch (NoSuchAlgorithmException e) {
      throw new EvalException(e.getMessage(), e);
    }
    if (key.length != 48) {
      throw Starlark.errorf("Unexpected key size - was expecting 48, but got: %d", key.length);
    }
    CipherParameters keyIv = new ParametersWithIV(new KeyParameter(key, 0, 32), key, 32, 48 - 32);
    //AES256 CTR is SICBlockCipher
    BufferedBlockCipher cipher = new BufferedBlockCipher(
      new SICBlockCipher(
        new AESEngine()));
    cipher.init(false, keyIv);

    byte[] result = new byte[cipher.getOutputSize(encrypted.size())];
    int length = cipher.processBytes(
      encrypted.toByteArray(), 0, result.length, result, 0);
    try {
      length += cipher.doFinal(result, length);
    } catch (InvalidCipherTextException e) {
      throw new EvalException(e.getMessage(), e);
    }
    return StarlarkBytes.of(thread.mutability(), result);
  }

  @StarlarkMethod(
    name = "DSA", structField = true
  )
  public LarkyDigitalSignatureAlgorithm DSA() throws EvalException {
    return LarkyDigitalSignatureAlgorithm.INSTANCE;
  }

  @StarlarkMethod(
    name = "ECC", structField = true
  )
  public LarkyEllipticCurveCryptography ECC() throws EvalException {
    return LarkyEllipticCurveCryptography.INSTANCE;
  }

}
