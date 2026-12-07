package com.verygood.security.larky.modules.multidict;

import com.verygood.security.larky.modules.types.PyProtocols;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import javax.annotation.Nullable;
import net.starlark.java.eval.Dict;
import net.starlark.java.eval.EvalException;
import net.starlark.java.eval.Printer;
import net.starlark.java.eval.Starlark;
import net.starlark.java.eval.StarlarkSemantics;
import net.starlark.java.eval.StarlarkThread;
import net.starlark.java.eval.Tuple;
import net.starlark.java.lib.StarlarkEncodable;

/**
 * HTTP headers ({@code VGSCIMultiDict}): a case-insensitive multidict whose lines are the header
 * lines, and whose names read as HTTP field values.
 *
 * <p>A name's value is its field value, as HTTP combines several lines of one name (RFC 9110,
 * section 5.3), and as the dict that response headers were before held it: one line's value as it
 * is, or every line's value, in order, joined with ",". So {@code h[k]}, {@code get}, {@code
 * setdefault} and {@code pop} read every line of a name, as {@code h[k] = v} replaces every line of
 * it, and a script that reads a list header and writes it back keeps every value. {@code getone},
 * {@code getall}, {@code popone}, {@code len} and the views still see the lines.
 *
 * <p>{@code json.dumps} encodes the headers as an object of each name to its field value, and
 * {@code str()} lists the lines as {@code {"key": repr(value), ...}}, as the Starlark
 * VGSCIMultiDict's {@code __str__} did.
 */
public final class LarkyHttpMultiDict extends LarkyMultiDict implements StarlarkEncodable {

  private LarkyHttpMultiDict(Object cls, String name, StarlarkThread thread) {
    super(cls, name, true, thread);
  }

  /** {@code VGSCIMultiDict(*args, **kwargs)}: {@code cls} is the facade function. */
  static LarkyHttpMultiDict create(
      Object cls, String name, Tuple args, Dict<String, Object> kwargs, StarlarkThread thread)
      throws EvalException, InterruptedException {
    LarkyHttpMultiDict headers = new LarkyHttpMultiDict(cls, name, thread);
    headers.extend(args, kwargs, name, false, thread);
    return headers;
  }

  @Override
  Object valueOf(StarlarkThread thread, Object key, @Nullable Object dflt) throws EvalException {
    List<Object> values = valuesOf(thread, key);
    if (values.isEmpty()) {
      if (dflt != null) {
        return dflt;
      }
      throw keyNotFound(thread, key);
    }
    return fieldValue(values);
  }

  /** Removes every line of a name and returns its field value. */
  @Override
  Object popValue(StarlarkThread thread, Object key, @Nullable Object dflt) throws EvalException {
    List<Object> values = valuesOf(thread, key);
    if (values.isEmpty()) {
      if (dflt != null) {
        return dflt;
      }
      throw keyError(thread, key);
    }
    // the field value first, then the removal, so a value whose str() fails removes nothing
    Object value = fieldValue(values);
    popall(thread, key, null);
    return value;
  }

  /** A present name's field value, as get() reads it; else adds {@code dflt} and returns it. */
  @Override
  Object setdefault(StarlarkThread thread, Object key, Object dflt)
      throws EvalException, InterruptedException {
    List<Object> values = valuesOf(thread, key);
    if (!values.isEmpty()) {
      return fieldValue(values);
    }
    add(thread, key, dflt);
    return dflt;
  }

  /** One value as it is; several as their text joined with ",", as repeated header lines combine. */
  private Object fieldValue(List<Object> values) {
    if (values.size() == 1) {
      return values.get(0);
    }
    // a separator between every two lines, so empty values keep their place: "", "v" is ",v"
    StringJoiner text = new StringJoiner(",");
    for (Object value : values) {
      text.add(value instanceof String s ? s : Starlark.str(value, semantics()));
    }
    return text.toString();
  }

  /** An object of each name, spelled as its first line spells it, to its field value. */
  @Override
  public Object objectForEncoding(StarlarkSemantics semantics) {
    // one step per line, as for every operation that visits the lines
    chargeLines();
    Map<Object, Object> fields = new LinkedHashMap<>();
    for (Map.Entry<Object, Collection<Object>> e : asMap().entrySet()) {
      fields.put(e.getKey(), fieldValue(new ArrayList<>(e.getValue())));
    }
    return Dict.immutableCopyOf(fields);
  }

  @Override
  public void str(Printer printer, StarlarkSemantics semantics) {
    if (overridden(PyProtocols.__STR__)) {
      super.str(printer, semantics);
      return;
    }
    printer.append("{");
    String[] separator = {""};
    forEachLine((key, value) -> {
      printer.append(separator[0]).append("\"").append(Starlark.str(key, semantics)).append("\": ")
          .append(Starlark.repr(value, semantics));
      separator[0] = ", ";
    });
    printer.append("}");
  }
}
