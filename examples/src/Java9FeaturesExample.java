// Examples made by Claude Opus 4.5

import java.io.*;
import java.util.*;


/**
 * Examples of Java 9 features desugared by the compiler: <br>
 *
 * <strong>PRIVATE_SAFE_VARARGS</strong>
 * <pre>
 * // Source (Java 9+):
 * @SafeVarargs
 * private void method(List&lt;String&gt;... lists) { }
 *
 * // Decompiled (Java 8): same code, annotation preserved
 * </pre>
 * <p>
 * <strong>DIAMOND_WITH_ANONYMOUS_CLASS_CREATION</strong>
 * <pre>
 * // Source (Java 9+):
 * List&lt;String&gt; list = new ArrayList&lt;&gt;() { };
 *
 * // Decompiled (Java 8):
 * List&lt;String&gt; list = new ArrayList&lt;String&gt;() { };
 * </pre>
 * <p>
 * <strong>EFFECTIVELY_FINAL_VARIABLES_IN_TRY_WITH_RESOURCES</strong>
 * <pre>
 * // Source (Java 9+):
 * Closeable c = ...;
 * try (c) { }
 *
 * // Decompiled (Java 8):
 * Closeable c = ...;
 * try (Closeable c2 = c) { }
 * </pre>
 * <p>
 * <strong>PRIVATE_INTERFACE_METHODS</strong>
 * <pre>
 * // Source (Java 9+):
 * interface I {
 *   private String helper() { return "!"; }
 *   default String greet() { return "Hi" + helper(); }
 * }
 *
 * // Decompiled (Java 8): same code (private methods in interfaces supported in bytecode)
 * </pre>
 * <p>
 * <strong>MODULES</strong>
 * <pre>
 * // Source (Java 9+), in module-info.java:
 * module jabel.examples {
 *   requires java.sql;
 * }
 *
 * // Decompiled (Java 8): same descriptor with the Java 9 version, which is ignored
 * </pre>
 */
public class Java9FeaturesExample {
  interface WithPrivateMethods {
    private String helper() { return "!"; }
    default String greet(String name) { return "Hello " + name + helper(); }
  }

  @SafeVarargs
  private String join(List<String>... lists) {
    StringBuilder sb = new StringBuilder();
    for (List<String> list : lists) sb.append(list);
    return sb.toString();
  }

  String features() throws Exception {
    List<String> upper = new ArrayList<>() {
      @Override
      public boolean add(String s) {
        return super.add(s.toUpperCase());
      }
    };
    upper.add("a");
    StringBuilder log = new StringBuilder();
    Closeable resource = () -> log.append("closed");
    try (resource) {
      log.append("used ");
    }
    return join(upper, Arrays.asList("b")) + " " + new WithPrivateMethods() {}.greet("c") + " " + log;
  }

  static String moduleVersions() throws IOException {
    return "descriptor " + version("module-info.class") + ", class " + version("Java9FeaturesExample.class");
  }

  private static int version(String file) throws IOException {
    InputStream in = Java9FeaturesExample.class.getResourceAsStream(file);
    try (in) {
      in.skip(7);
      return in.read();
    }
  }
}
