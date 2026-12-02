// Examples made by Claude Opus 4.5 and 5.5

/**
 * Examples of Java 14 features desugared by the compiler: <br>
 *
 * <strong>SWITCH_MULTIPLE_CASE_LABELS</strong>
 * <pre>
 * // Source (Java 14+):
 * case SAT, SUN -&gt; "weekend";
 *
 * // Decompiled (Java 8):
 * case SAT:
 * case SUN:
 *   return "weekend";
 * </pre>
 * <p>
 * <strong>SWITCH_RULE (arrow syntax)</strong>
 * <pre>
 * // Source (Java 14+):
 * case MON -&gt; "monday";
 *
 * // Decompiled (Java 8):
 * case MON:
 *   return "monday";
 * </pre>
 * <p>
 * <strong>SWITCH_EXPRESSION</strong>
 * <pre>
 * // Source (Java 14+):
 * String result = switch (day) {
 *   case MON -&gt; "monday";
 *   default -&gt; { yield "other"; }
 * };
 *
 * // Decompiled (Java 8):
 * String result;
 * switch (day) {
 *   case MON:
 *     result = "monday";
 *     break;
 *   default:
 *     result = "other";
 * }
 * </pre>
 */
public class Java14FeaturesExample {
  enum Day { MON, TUE, WED, THU, FRI, SAT, SUN }

  class Builder {
    int n;

    Builder add(int value) {
      n += value;
      return this;
    }
  }

  String expressions(Day day) {
    return (switch (day) {
      case SAT, SUN -> "WEEKEND";
      case MON -> "MONDAY";
      case TUE, WED, THU -> {
        int n = day.ordinal();
        yield "DAY " + n;
      }
      case FRI -> "FRIDAY";
    }).toLowerCase();
  }

  String statements(int a) {
    StringBuilder sb = new StringBuilder();
    switch (a) {
      case 1 -> sb.append("one, ");
      case 2 -> {
        sb.append("two");
        return sb.toString();
      }
    }
    return sb.append("end").toString();
  }

  int contexts(String str) {
    return new Builder().add(1).add(switch (switch (str) {
      case "test": {
        str = "";
        yield 1;
      }
      default: yield 2;
    }) {
      case 1 -> str.isEmpty() ? 10 : -1;
      default -> 20;
    }).add(4).n;
  }
  
  int[] asArrayElements(int a, int b) {
    return new int[]{
      switch (a) { case 1 -> 10; default -> 0; },
      switch (b) { case 2 -> 20; default -> 0; }
    };
  }

}
