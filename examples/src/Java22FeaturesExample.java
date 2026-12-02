// Examples made by Claude Opus 4.5

import java.util.Arrays;
import java.util.function.BiFunction;


/**
 * Examples of Java 22 features desugared by the compiler: <br>
 *
 * <strong>UNNAMED_VARIABLES</strong>
 * <pre>
 * // Source (Java 22+):
 * for (var _ : list) { count++; }
 * try { } catch (Exception _) { }
 * list.forEach(_ -&gt; count++);
 *
 * // Decompiled (Java 8):
 * for (String $unused : list) { count++; }
 * try { } catch (Exception $unused) { }
 * list.forEach($unused -&gt; count++);
 * </pre>
 */
public class Java22FeaturesExample {
  record Pair(Object a, Object b) {}

  String unnamedVariables() {
    var list = Arrays.asList("a", "b", "c");
    int count = 0;
    for (var _ : list) count++;
    try { Integer.parseInt("x"); }
    catch (NumberFormatException _) { count += 10; }
    int[] calls = {0};
    list.forEach(_ -> calls[0]++);
    list.sort((_, _) -> 0);
    BiFunction<Integer, Integer, Integer> first = (a, _) -> a;
    return count + " " + calls[0] + " " + first.apply(7, 8);
  }

  String unnamedPatterns(Object obj) {
    return switch (obj) {
      case Pair(String s, _) -> "string " + s;
      case Pair(_, Integer i) -> "int " + i;
      case Integer _, Long _ -> "number";
      default -> "other";
    };
  }
}
