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

import org.bouncycastle.crypto.ec.CustomNamedCurves;
import org.bouncycastle.math.ec.ECCurve;
import org.jetbrains.annotations.Nullable;

public class LarkyECCurve implements StarlarkValue {
  private final Supplier<ECCurve> curve;
  @Nullable private final String standardName;

  public LarkyECCurve(ECCurve curve) {
    this(() -> curve, null);
  }

  public LarkyECCurve(Supplier<ECCurve> curve, @Nullable String standardName) {
    this.curve = Suppliers.memoize(curve);
    this.standardName = standardName;
  }

  @StarlarkMethod(name = "point", parameters = {
    @Param(name = "xb", allowedTypes = {@ParamType(type = StarlarkInt.class)}),
    @Param(name = "yb", allowedTypes = {@ParamType(type = StarlarkInt.class)}),
  })
  public LarkyECPoint point(StarlarkInt xb, StarlarkInt yb) throws EvalException {
    BigInteger x = xb.toBigInteger();
    BigInteger y = yb.toBigInteger();
    return LarkyECPoint.create(curve.get(), x, y);

  }

  @StarlarkMethod(name = "infinity")
  public LarkyECPoint pointAtInfinity() {
    return LarkyECPoint.infinity(curve.get());
  }

  @StarlarkMethod(name = "_generator", documented = false)
  public LarkyECPoint generator() throws EvalException {
    if (standardName == null) {
      throw Starlark.errorf("generator is only available for standard curves");
    }
    // Import the fixed base point into this evaluation's curve.
    return new LarkyECPoint(
        () -> curve.get().importPoint(CustomNamedCurves.getByName(standardName).getG()));
  }
}
