// Examples made by Claude Opus 4.6

import java.util.Date;
import module java.base;
import module java.sql;


/**
 * Examples of Java 25 features: <br>
 *
 * <strong>FLEXIBLE_CONSTRUCTORS</strong>
 * <pre>
 * // Source (Java 25+):
 * class Child extends Parent {
 *   Child(int value) {
 *     if (value &lt; 0) throw new IllegalArgumentException();
 *     int processed = value * 2;
 *     super(processed);
 *   }
 * }
 *
 * // Decompiled (Java 8): (same because jvm always allowed it)
 * class Child extends Parent {
 *   Child(int value) {
 *     if (value &lt; 0) throw new IllegalArgumentException();
 *     int processed = value * 2;
 *     super(processed);
 *   }
 * }
 * </pre>
 * <p>
 * <strong>MODULE_IMPORTS</strong>
 * <pre>
 * // Source (Java 25+):
 * import module java.sql;
 * Connection connection;
 *
 * // Decompiled (Java 8):
 * java.sql.Connection connection;
 * </pre>
 * <p>
 * <strong>Instance main methods (JEP 512)</strong>
 * <pre>
 * // Source (Java 25+):
 * class Main {
 *   void main() {}
 * }
 * class Child extends Main {}
 *
 * // Decompiled (Java 8):
 * class Main {
 *   void main() {}
 *   public static synthetic void main(String[] args) { new Main().main(); }
 * }
 * class Child extends Main {
 *   public static synthetic void main(String[] args) { new Child().main(); }
 * }
 * </pre>
 */
public class Java25FeaturesExample {
  String str;
  static String launched;

  void main() throws Exception {
    System.out.println("Bridged entry point");
    str = "";
    launched = getClass().getSimpleName();
  }

  /** Call via reflection as the bridge is synthetic. */
  static String launch(Class<?> mainClass) throws ReflectiveOperationException {
    mainClass.getMethod("main", String[].class).invoke(null, (Object)new String[0]);
    return launched;
  }

  static class Parent {
    final int value;
    Parent(int value) { this.value = value; }
  }

  // Complex loop in prologue
  static class ComplexPrologue extends Parent {
    ComplexPrologue(int n) {
      if (n < 0) throw new IllegalArgumentException();
      int sum = 0;
      for (int i = 0; i < n; i++) {
        if (i % 2 == 0) sum += i;
      }
      super(sum > 100 ? 100 : sum);
    }
  }

  // Epilogue reuses multiple prologue variables
  static class ManyLocals extends Parent {
    final String label;
    final double ratio;
    ManyLocals(int a, int b) {
      String lbl = a + "/" + b;
      double r = b != 0 ? (double)a / b : 0.0;
      int sum = a + b;
      super(sum);
      this.label = lbl;
      this.ratio = r;
    }
  }

  // Existing Object[] / (Object[], Void) constructors must not clash
  static class SpoofChild extends Parent {
    boolean spoofed;

    SpoofChild(int value) {
      super(value);
    }

    // Spoof: (Object[])
    SpoofChild(Object[] args) {
      boolean s = false;
      if (args.length > 0) s = true;
      this(0);
      spoofed = s;
    }

    // Spoof: (Object[], Void)
    SpoofChild(Object[] args, Void v) {
      this((int)(Integer)args[0]);
      this.spoofed = true;
    }

    // Another flex in the same spoofed class
    SpoofChild(String s) {
      int parsed = Integer.parseInt(s);
      super(parsed);
    }

    @Override
    public String toString() {
      return value + (spoofed ? " spoofed" : "");
    }
  }

  static String constructors() {
    var prologue = new ComplexPrologue(10); // 0 + 2 + 4 + 6 + 8
    var locals = new ManyLocals(10, 4);
    return prologue.value + ", " + locals.value + " " + locals.label + " " + locals.ratio + ", " +
           new SpoofChild(99) + ", " + new SpoofChild(new Object[] {1}) + ", " +
           new SpoofChild(new Object[] {5}, null) + ", " + new SpoofChild("7");
  }

  static String moduleImports() {
    List<Object> list = new ArrayList<>(Arrays.asList(new Date(0).getClass(), Types.INTEGER, Level.INFO));
    return list.stream().map(String::valueOf).collect(Collectors.joining(", "));
  }
}

// Inherits the instance main, and must be top-level to be launched
class MainChild extends Java25FeaturesExample {}
