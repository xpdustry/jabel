// Examples made by Claude Opus 4.5 and 5.5

import java.util.List;
import java.util.Objects;


/**
 * Examples of Java 16 features desugared by the compiler: <br>
 *
 * <strong>PATTERN_MATCHING_IN_INSTANCEOF</strong>
 * <pre>
 * // Source (Java 16+):
 * if (obj instanceof String s) {
 *   System.out.println(s.length());
 * }
 *
 * // Decompiled (Java 8):
 * if (obj instanceof String) {
 *   String s = (String) obj;
 *   System.out.println(s.length());
 * }
 * </pre>
 * <p>
 * <strong>RECORDS</strong>
 * <pre>
 * // Source (Java 16+):
 * record Point(int x, int y) { }
 *
 * // Decompiled (Java 8):
 * final class Point {
 *   private final int x;
 *   private final int y;
 *   Point(int x, int y) { this.x = x; this.y = y; }
 *   public int x() { return x; }
 *   public int y() { return y; }
 *   public final boolean equals(Object o) { ... }
 *   public final int hashCode() { ... }
 *   public final String toString() { ... }
 * }
 * </pre>
 */
public class Java16FeaturesExample {
  record Pair<A, B>(A first, B second) {}

  record Point(int x, int y) {
    public Point(int x, int y) {
      if (x > Short.MAX_VALUE) throw new IllegalArgumentException("x");
      this.x = x;
      this.y = y;
    }
  }

  record Person(String name, int age) {
    static int created;

    Person {
      Objects.requireNonNull(name);
      if (age < 0) throw new IllegalArgumentException("age");
      created++;
    }

    public String name() {
      return name.toUpperCase();
    }
  }

  static class Shadowing {
    // Try to shadow java.lang.Object
    static class Object {}

    record Overload(int a) {
      public boolean equals(Object o) {
        return true;
      }
    }
  }

  record Primitives(boolean z, byte b, short s, char c, int i, long l, float f, double d, String str) {
    String toString(String unit) {
      return d + unit;
    }
  }

  record Spy(String name, StringBuilder calls) {
    @Override
    public boolean equals(Object o) {
      calls.append(name);
      return o instanceof Spy s && s.name.equals(name);
    }
  }

  record Ordered(Spy a, Spy b, Spy c) {}

  String records() {
    var pair = new Pair<>("a", 1);
    var point = new Point(3, 4);
    var person = new Person("bob", 42);
    String invalid;
    try {
      new Point(Short.MAX_VALUE + 1, 0);
      invalid = "accepted";
    } catch (IllegalArgumentException e) {
      invalid = "rejected " + e.getMessage();
    }
    return pair + " " + point + " " + person + " " + person.name() + " " + (point.x() + point.y()) + " " +
           pair.equals(new Pair<>("a", 1)) + " " + (point.hashCode() == new Point(3, 4).hashCode()) + " " +
           invalid + " " + Person.created;
  }

  String recordsEquality() {
    var p = new Primitives(true, (byte)1, (short)2, 'c', 3, 4L, Float.NaN, 0d, "s");
    Primitives[] others = {
      new Primitives(true, (byte)1, (short)2, 'c', 3, 4L, Float.NaN, 0d, new String("s")),
      new Primitives(true, (byte)1, (short)2, 'c', 3, 4L, Float.NaN, -0d, "s"),
      new Primitives(false, (byte)1, (short)2, 'c', 3, 4L, Float.NaN, 0d, "s"),
      new Primitives(true, (byte)9, (short)2, 'c', 3, 4L, Float.NaN, 0d, "s"),
      new Primitives(true, (byte)1, (short)2, 'c', 3, 9L, Float.NaN, 0d, "s"),
      new Primitives(true, (byte)1, (short)2, 'c', 3, 4L, Float.NaN, 0d, "t"),
    };
    StringBuilder equalities = new StringBuilder();
    for (var other : others) equalities.append(p.equals(other) ? 'T' : 'F');
    var overload = new Shadowing.Overload(1);
    var calls = new StringBuilder();
    new Ordered(new Spy("a", calls), new Spy("b", calls), new Spy("c", calls))
      .equals(new Ordered(new Spy("a", calls), new Spy("x", calls), new Spy("c", calls)));
    return equalities + " " + p.hashCode() + " " + (p.hashCode() == others[0].hashCode()) + " " +
           overload.equals((Object)new Shadowing.Overload(1)) + " " +
           overload.equals((Object)new Shadowing.Overload(2)) + " " + calls + " " + p.toString("m") + " " + p;
  }

  String instanceofPatterns(Object obj) {
    if (!(obj instanceof CharSequence cs)) {
      return obj instanceof Integer i && i > 0 ? "positive " + i :
             obj instanceof List<?> list ? "list " + list.size() : "other";
    }
    return cs instanceof String s && s.length() > 3 ? "long " + s.toUpperCase() : "short " + cs.length();
  }
}
