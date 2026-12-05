// Examples made by Claude Opus 4.5 and 5.5

import java.util.function.Function;


/**
 * Examples of Java 21 features with manual desugaring: <br>
 *
 * <strong>CASE_NULL</strong>
 *
 * <pre>
 * // Source (Java 21+):
 * switch (str) {
 *   case null -&gt; "null";
 *   case "a" -&gt; "A";
 *   default -&gt; "other";
 * }
 *
 * // Decompiled (Java 8):
 * switch (str == null ? -1 : str.equals("a") ? 0 : 1) {
 *   case -1: return "null";
 *   case 0: return "A";
 *   default: return "other";
 * }
 * </pre>
 * <p>
 * <strong>PATTERN_SWITCH</strong>
 *
 * <pre>
 * // Source (Java 21+):
 * switch (obj) {
 *   case String s -&gt; s.length();
 *   case Integer i -&gt; i;
 *   default -&gt; 0;
 * }
 *
 * // Decompiled (Java 8):
 * switch (Objects.requireNonNull(obj) instanceof String ? 0 : obj instanceof Integer ? 1 : 2) {
 *   case 0: {
 *     String s = (String) obj;
 *     return s.length();
 *   }
 *   case 1: {
 *     Integer i = (Integer) obj;
 *     return i;
 *   }
 *   default: return 0;
 * }
 * </pre>
 * <p>
 * <strong>RECORD_PATTERNS</strong>
 *
 * <pre>
 * // Source (Java 21+):
 * if (obj instanceof Point(int x, int y)) {
 *   return x + y;
 * }
 *
 * // Decompiled (Java 8):
 * if (obj instanceof Point) {
 *   Point p = (Point)obj;
 *   int x, y;
 *   try {
 *     x = p.x();
 *     y = p.y();
 *   } catch (Throwable t) {
 *     throw new RuntimeException(t.toString(), t);
 *   }
 *   return x + y;
 * }
 * </pre>
 * <p>
 * <strong>UNCONDITIONAL_PATTERN_IN_INSTANCEOF</strong>
 *
 * <pre>
 * // Source (Java 21+):
 * if (str instanceof CharSequence cs) {
 * } // always true for non-null
 *
 * // Decompiled (Java 8):
 * if (str instanceof CharSequence) {
 *   CharSequence cs = str;
 * }
 * </pre>
 */
public class Java21FeaturesExample {
  /** The initializer of an enum must not use the enum before its initialization. */
  enum Init {
    START, END;

    static final String MSG = describe(START);

    static String describe(Init init) {
      return switch (init) {
        case START -> "starting";
        case END -> "ending";
        case null -> "unknown";
      };
    }
  }

  enum Day { MON, TUE, WED, THU, FRI, SAT, SUN }

  sealed interface Answer permits Vote {}

  enum Vote implements Answer { YES, NO }

  static boolean lazyInitialized;

  enum Lazy {
    A;

    static { lazyInitialized = true; }
  }

  record Point(int x, int y) {}

  record Triangle(Point a, Point b, Point c) {}

  record Shape(String name, Triangle triangle) {}

  record Pair(Object a, Object b) {}

  record Checked(int value) {
    public int value() {
      if (value < 0) throw new IllegalStateException("negative");
      return value;
    }
  }

  class Builder {
    int n;

    Builder add(int value) {
      n += value;
      return this;
    }
  }

  record Logged(StringBuilder log, int a, int b) {
    public int a() {
      log.append('a');
      return a;
    }

    public int b() {
      log.append('b');
      return b;
    }
  }

  String enums(Day day) {
    String result = "";
    switch (day) {
      case SAT:
        result += "saturday";
        break;
      case Day d when d.ordinal() >= Day.SAT.ordinal():
        result += "weekend";
        break;
      case null:
        result += "null, ";
      case MON, Day.TUE:
        result += "start";
        break;
      case FRI:
        result += "friday, ";
      case WED, THU, SUN:
        result += "weekday";
    }
    return result;
  }

  static final String FOO = "foo";

  String strings(String s) {
    return switch (s) {
      case FOO:
        yield "foo";
      case String x when x.length() > 2:
        yield "long";
      case "b", "abcd": // "abcd" is taken by the guard
        yield "b";
      case String x when x instanceof CharSequence cs && cs.length() == 0: { // An unconditional instanceof
        int length = cs.length();
        yield "empty " + length;
      }
      case null, default:
        yield "null or other";
    };
  }

  String integers(Integer i) {
    return switch (i) {
      case 6, 7 -> "weekend";
      case null -> "unknown";
      case 1, 2, 3, 4, 5 -> "weekday";
      default -> "not a day";
    };
  }

  String floats(Float f) {
    return switch (f) {
      case 6f, 7f -> "weekend";
      case null -> "unknown";
      case Float x when x < 0 -> (f = 10f) + " " + x;
      default -> "not a day";
    };
  }

  String patterns(Object obj) {
    StringBuilder sb = new StringBuilder();
    switch (obj) {
      case String s when s.isEmpty() -> sb.append("empty");
      case String s when s.length() < 5 -> sb.append("short");
      case Integer i -> sb.append("int ").append(i + 1);
      case String s -> { // Doesn't fall through the next cases
        int length = s.length();
        sb.append("long ").append(length);
      }
      case Class<?> c when c == Integer.class -> sb.append("Int");
      case Class<?> c -> sb.append("class ").append(c.getSimpleName());
      case int[] a -> sb.append("ints ").append(a.length);
      case String[] a -> sb.append("strings ").append(a.length);
      case Double d -> throw new IllegalArgumentException("double");
      case null -> sb.append("null");
      default -> sb.append("other");
    }
    return sb.toString();
  }

  String recordPatterns(Object obj) {
    String result = "";
    switch (obj) {
      case Point(int x, int y) when x == 0 && y == 0:
        result = "origin";
        break;
      case Point(int x, int y) when x > 100:
        result = "far " + y + ", ";
      case null:
        result += "null";
        break;
      case Point(int x, int y):
        result = "point " + (x + y);
        break;
      case Triangle(Point a, Point(int bx, int by), var c):
        obj = "reassigned";
        result = "triangle " + (a.x() + bx + by + c.y());
        break;
      case Shape(var name, Triangle(var a, var b, Point(int cx, int cy))) when name.equals("line"):
        result = "line " + cx + cy;
        break;
      case Pair(String a, Integer b):
        result = "string+int";
        break;
      case Pair(Pair(var x, var y), var b):
        result = "pair+any";
        break;
      case Pair(var a, var b) when a instanceof String s && !s.isEmpty():
        result = "string " + s; 
        break;
      case Day.MON:
        result = "monday";
        break;
      case Lazy.A:
        result = "lazy";
        break;
      case Pair p:
        result = "pair, ";
      default:
        result += "other";
    }
    return result + (obj instanceof Shape(String name, Triangle(var a, Point(int bx, int by), var c)) &&
                     name.length() > 4 ? " named " + name + by : "");
  }

  // The compiler wraps the exception of an accessor in a MatchException, which doesn't exist in Java 8
  static String unwrap(RuntimeException e) {
    return e.getCause() instanceof IllegalStateException c ? "wrapped " + c.getMessage() : "not wrapped " + e;
  }

  String accessors(Object obj) {
    String instanceOf, inSwitch, inLambda;
    try { instanceOf = obj instanceof Checked(int v) ? "value " + v : "other"; }
    catch (RuntimeException e) { instanceOf = unwrap(e); }
    try {
      // Each accessor is called once per case, in order, before the guard
      inSwitch = switch (obj) {
        case Checked(int v) -> "value " + v;
        case Logged(var l, int x, int y) when x > y -> "greater " + l;
        case Logged(var l, int x, int y) -> "other " + x + " " + l;
        default -> "other";
      };
    } catch (RuntimeException e) {
      inSwitch = unwrap(e);
    }
    Function<Object, String> lambda = o -> switch (o) {
      case Checked(int v) -> "value " + v;
      default -> "other";
    };
    try { inLambda = lambda.apply(obj); }
    catch (RuntimeException e) { inLambda = unwrap(e); }
    return instanceOf + ", " + inSwitch + ", " + inLambda;
  }

  static int calls;

  static Object count(Object o) {
    calls++;
    return o;
  }

  static final String FIELD = switch (count("field")) {
    case String s when s.isEmpty() -> "empty";
    case String s -> s;
    default -> "other";
  };
  static final int FIELD_CALLS = calls;

  String contexts(Object obj) {
    // In a ternary, with assignments and a binding of the guard
    String assigned = "unassigned";
    String ternary = obj instanceof CharSequence ? "<" + switch (obj) {
      case Object o when o instanceof String s -> assigned = "string " + s.length();
      default -> assigned = "other";
    } + ">" : "not a char sequence";
    // In a condition, with a nested switch
    String condition = "not positive";
    if (switch (obj) {
      case String s -> switch ((Object)s.length()) {
        case Integer i when i > 3 -> i;
        default -> 0;
      };
      default -> -1;
    } > 0) condition = "positive";
    // As a condition, assigning a variable used by the branch
    String first;
    if (switch (obj) {
      case String s -> (first = s.substring(0, 1)) != null;
      default -> false;
    }) condition += " " + first;
    // In the arguments of chained calls, which must evaluate the selector once
    calls = 0;
    Function<Object, Integer> lambda = x -> new Builder().add(1).add(switch (count(x)) {
      case String s when s.length() > 5 -> s.length() - 5;
      case String s -> s.length();
      default -> 0;
    }).add(4).n;
    int args = lambda.apply(obj);
    return ternary + " " + assigned + ", " + condition + ", " + args + ", " + calls + " call";
  }

  String edgeCases(Object obj) {
    // Empty cases falling through, which cannot use their bindings
    switch (obj) {
      case Integer i:
      case String s:
      case Object o:
    }
    return switch (null) {
      case null -> "null selector";
      default -> "other";
    };
  }

  String withoutPatterns(Answer answer) {
    return switch (answer) {
      case Vote.YES -> "yes";
      case Vote.NO -> "no";
    };
  }
}


/** Another top-level class of the file, which is converted after the records of the first one. */
class Java21Helper {
  static String describe(Object o) {
    return switch (o) {
      case Java21FeaturesExample.Point(int x, int y) when x < 0 -> "negative";
      case Java21FeaturesExample.Point p -> "point";
      default -> "other";
    };
  }
}
