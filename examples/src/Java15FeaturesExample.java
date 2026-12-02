// Examples made by Claude Opus 4.5

/**
 * Examples of Java 15 features desugared by the compiler: <br>
 *
 * <strong>TEXT_BLOCKS</strong>
 * <pre>
 * // Source (Java 15+):
 * String s = """
 *   Hello
 *   World
 *   """;
 * String cont = """
 *   Single \
 *   line""";
 *
 * // Decompiled (Java 8):
 * String s = "Hello\nWorld\n";
 * String cont = "Single line";
 * </pre>
 */
public class Java15FeaturesExample {
  String textBlocks() {
    String basic = """
      Hello
        World
      """;
    String json = """
      {"name": "test"}""";
    String trailingSpace = """
      space \s
      """;
    String continuation = """
      single \
      line""";
    String formatted = String.format("""
      %s=%d""", "a", 1);
    return String.join("|", basic, json, trailingSpace, continuation, formatted);
  }
}
