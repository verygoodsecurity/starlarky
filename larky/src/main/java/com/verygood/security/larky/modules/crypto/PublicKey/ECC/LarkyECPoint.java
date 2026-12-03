package com.verygood.security.larky.modules.crypto.PublicKey.ECC;

import com.google.common.base.Supplier;
import com.google.common.base.Suppliers;
import java.math.BigInteger;

import net.starlark.java.annot.Param;
import net.starlark.java.annot.ParamType;
import net.starlark.java.annot.StarlarkMethod;
import net.starlark.java.eval.EvalException;
import net.starlark.java.eval.Starlark;
import net.starlark.java.eval.StarlarkInt;
import net.starlark.java.eval.StarlarkValue;
import net.starlark.java.eval.Tuple;

import org.bouncycastle.math.ec.ECCurve;
import org.bouncycastle.math.ec.ECPoint;
import org.jetbrains.annotations.Nullable;

public class LarkyECPoint implements StarlarkValue {
  @Nullable private ECPoint point;
  @Nullable private final Supplier<ECPoint> initialPoint;

  private LarkyECPoint(ECPoint point) {
    this.point = point;
    this.initialPoint = null;
  }

  LarkyECPoint(Supplier<ECPoint> initialPoint) {
    this.initialPoint = Suppliers.memoize(initialPoint);
  }

  private ECPoint point() {
    ECPoint current = point;
    return current != null ? current : initialPoint.get();
  }

  public static LarkyECPoint create(ECCurve curve, BigInteger x, BigInteger y) throws EvalException {
    ECPoint point = curve.createPoint(x, y);
    if (!point.isValid()) {
      throw Starlark.errorf("ValueError: The EC point does not belong to the curve");
    }
    return new LarkyECPoint(point);
  }

  public static LarkyECPoint infinity(ECCurve curve) {
    return new LarkyECPoint(curve.getInfinity());
  }

  @StarlarkMethod(name = "negate")
  public LarkyECPoint negate() {
    this.point = point().normalize().negate();
    return this;
  }

  @StarlarkMethod(name = "is_infinity")
  public boolean isInfinity() {
    return point().isInfinity();
  }

  @StarlarkMethod(name = "as_tuple")
  public Tuple asTuple() {
    /*
     The way PyCryptodome represents infinity is (0, 0), so we must
     match this behavior.

     Really, this should probably be in the ECCPoint class itself instead
     of here.
    */
    ECPoint current = point();
    if (current.isInfinity()) {
      return Tuple.of(StarlarkInt.of(0), StarlarkInt.of(0));
    }
    return Tuple.of(
      StarlarkInt.of(current.getXCoord().toBigInteger()),
      StarlarkInt.of(current.getYCoord().toBigInteger())
    );
  }

  @StarlarkMethod(name = "twice")
  public LarkyECPoint twice() {
    this.point = point().twice().normalize();
    return this;
  }

  @StarlarkMethod(name = "add", parameters = {@Param(name = "point", allowedTypes = {@ParamType(type = LarkyECPoint.class)})})
  public LarkyECPoint add(LarkyECPoint other) throws EvalException {
    ECPoint current = point();
    ECPoint addend = other.point();
    if (!current.getCurve().equals(addend.getCurve())) {
      throw Starlark.errorf("ValueError: EC points are not on the same curve");
    }
    this.point = current.add(addend).normalize();
    return this;
  }

  @StarlarkMethod(name = "multiply", parameters = {@Param(name = "point", allowedTypes = {@ParamType(type = StarlarkInt.class)})})
  public LarkyECPoint multiply(StarlarkInt scale) {
    this.point = point().multiply(scale.toBigInteger()).normalize();
    return this;
  }

  @Override
  public boolean equals(final Object that) {
    return that instanceof LarkyECPoint other && point().equals(other.point());
  }

  @Override
  public int hashCode() {
    return point().normalize().hashCode();
  }
}
