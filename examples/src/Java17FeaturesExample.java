// Examples made by Claude Opus 4.5 and 5.5

/**
 * Examples of Java 17 features desugared by the compiler: <br>
 *
 * <strong>SEALED_CLASSES</strong>
 * <pre>
 * // Source (Java 17+):
 * public sealed class Shape permits Circle, Square { }
 * public final class Circle extends Shape { }
 * public non-sealed class Square extends Shape { }
 *
 * // Decompiled (Java 8):
 * public class Shape { }  // sealed and permits removed
 * public final class Circle extends Shape { }
 * public class Square extends Shape { }  // non-sealed removed
 * </pre>
 * <p>
 * <strong>REDUNDANT_STRICTFP</strong>
 * <pre>
 * // Source (Java 17+):
 * public strictfp class Math { }
 *
 * // Decompiled (Java 8): same code (strictfp kept but redundant since Java 17)
 * </pre>
 * <p>
 * <strong>PATTERN_SWITCH (preview since JDK 17)</strong>
 * <pre>
 * // Source (Java 17+ preview):
 * switch (obj) {
 *   case String s -> s.length();
 *   case Integer i -> i;
 *   default -> 0;
 * }
 * </pre>
 */
public class Java17FeaturesExample {
  sealed abstract class Shape permits Circle, Square, Rectangle {
    abstract String name();
  }

  final class Circle extends Shape {
    String name() { return "circle"; }
  }

  final class Square extends Shape {
    static String prefix() { return "square"; }

    String name() { return prefix(); }
  }

  non-sealed class Rectangle extends Shape {
    String name() { return "rectangle"; }
  }

  class Special extends Rectangle {
    String name() { return "special " + super.name(); }
  }

  strictfp double strictMethod(double a, double b) {
    return a * b + a / b;
  }

  String sealedAndStrictfp() {
    StringBuilder names = new StringBuilder();
    for (Shape s : new Shape[] {new Circle(), new Square(), new Special()}) names.append(s.name()).append(", ");
    return names.toString() + strictMethod(3, 2);
  }

  String patternSwitch(Object obj) {
    return switch (obj) {
      case String s -> "string " + s;
      case null -> "null";
      case Integer i -> "int " + i;
      default -> "other";
    };
  }
}
