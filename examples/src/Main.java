// Examples made by Claude Opus 4.5 and 5.5

import java.util.Arrays;
import java.util.function.Function;


/** Main class to demonstrate all Java 9-25 features desugared by Jabel, which checks their results. */
class Main {
  static int failures;

  public static void main(String[] args) throws Exception {
    System.out.println("=== Jabel Feature Examples ===");

    System.out.println("\n--- Java 9 Features ---");
    check("features", "[A][b] Hello c! used closed", new Java9FeaturesExample().features());
    check("module", "descriptor 53, class 52", Java9FeaturesExample.moduleVersions());

    System.out.println("\n--- Java 10 Features ---");
    check("inferred types", "[item0, item1, item2] 15", new Java10FeaturesExample().inferredTypes());

    System.out.println("\n--- Java 11 Features ---");
    check("lambda parameters", "helloworld 3", new Java11FeaturesExample().lambdaParameters());

    System.out.println("\n--- Java 14 Features ---");
    var java14 = new Java14FeaturesExample();
    check("switch expressions", "weekend | monday | day 2 | friday",
          each(java14::expressions, Java14FeaturesExample.Day.SAT, Java14FeaturesExample.Day.MON,
               Java14FeaturesExample.Day.WED, Java14FeaturesExample.Day.FRI));
    check("switch statements", "one, end | two | end", each(java14::statements, 1, 2, 16));
    check("switch contexts", "15 | 25", java14.contexts("test") + " | " + java14.contexts("x"));

    System.out.println("\n--- Java 15 Features ---");
    check("text blocks", "Hello\\n  World\\n|{\"name\": \"test\"}|space  \\n|single line|a=1",
          new Java15FeaturesExample().textBlocks().replace("\n", "\\n"));

    System.out.println("\n--- Java 16 Features ---");
    var java16 = new Java16FeaturesExample();
    check("records",
          "Pair[first=a, second=1] Point[x=3, y=4] Person[name=bob, age=42] BOB 7 true true rejected x 1",
          java16.records());
    check("records equality",
          "TFFFFF -6600929 true true false cb 0.0m " +
          "Primitives[z=true, b=1, s=2, c=c, i=3, l=4, f=NaN, d=0.0, str=s]",
          java16.recordsEquality());
    check("instanceof patterns", "long HELLO | short 3 | positive 5 | other | list 2 | other | other",
          each(java16::instanceofPatterns, "hello", "abc", 5, -1, Arrays.asList(1, 2), 1.5, null));

    System.out.println("\n--- Java 17 Features ---");
    var java17 = new Java17FeaturesExample();
    check("sealed and strictfp", "circle, square, special rectangle, 7.5", java17.sealedAndStrictfp());
    check("preview pattern switch", "string x | null | int 5 | other",
          each(java17::patternSwitch, "x", null, 5, 1.5));

    System.out.println("\n--- Java 21 Features ---");
    var java21 = new Java21FeaturesExample();
    check("enums", "null, start | saturday | weekend | start | start | friday, weekday | weekday",
          each(java21::enums, null, Java21FeaturesExample.Day.SAT, Java21FeaturesExample.Day.SUN,
               Java21FeaturesExample.Day.MON, Java21FeaturesExample.Day.TUE, Java21FeaturesExample.Day.FRI,
               Java21FeaturesExample.Day.WED));
    check("strings", "null or other | foo | long | b | empty 0 | null or other",
          each(java21::strings, null, "foo", "abcd", "b", "", "x"));
    check("integers", "weekend | unknown | weekday | not a day", each(java21::integers, 6, null, 3, 9));
    check("floats", "weekend | unknown | 10.0 -1.0 | not a day", each(java21::floats, 7f, null, -1f, 2f));
    check("patterns",
          "empty | short | long 7 | int 2 | Int | class String | ints 2 | strings 1 | " +
          "IllegalArgumentException | null | other",
          each(java21::patterns, "", "abc", "abcdefg", 1, Integer.class, String.class, new int[2],
               new String[1], 1.5, null, 'c'));
    var triangle = new Java21FeaturesExample.Triangle(new Java21FeaturesExample.Point(1, 2),
                                                      new Java21FeaturesExample.Point(3, 4),
                                                      new Java21FeaturesExample.Point(5, 6));
    check("record patterns",
          "origin | far 5, null | point 3 | triangle 14 | line 56 | other | other named square4 | " +
          "string+int | pair, other | pair, other | pair+any | string ab | monday | null | other",
          each(java21::recordPatterns,
               new Java21FeaturesExample.Point(0, 0), new Java21FeaturesExample.Point(200, 5),
               new Java21FeaturesExample.Point(1, 2), triangle,
               new Java21FeaturesExample.Shape("line", triangle), new Java21FeaturesExample.Shape("line", null),
               new Java21FeaturesExample.Shape("square", triangle), new Java21FeaturesExample.Pair("a", 1),
               new Java21FeaturesExample.Pair(1, 2), new Java21FeaturesExample.Pair(null, 2),
               new Java21FeaturesExample.Pair(new Java21FeaturesExample.Pair(1, 2), 3),
               new Java21FeaturesExample.Pair("ab", 2.0), Java21FeaturesExample.Day.MON, null, "x"));
    check("lazy enum initialized", "false", String.valueOf(Java21FeaturesExample.lazyInitialized));
    check("record accessors",
          "value 1, value 1, value 1 | wrapped negative, wrapped negative, wrapped negative | " +
          "other, greater ab, other | other, other 0 abab, other",
          each(java21::accessors,
               new Java21FeaturesExample.Checked(1), new Java21FeaturesExample.Checked(-1),
               new Java21FeaturesExample.Logged(new StringBuilder(), 2, 1),
               new Java21FeaturesExample.Logged(new StringBuilder(), 0, 1)));
    check("initializers", "field 1 starting", Java21FeaturesExample.FIELD + " " +
                                              Java21FeaturesExample.FIELD_CALLS + " " +
                                              Java21FeaturesExample.Init.MSG);
    check("contexts",
          "<string 8> string 8, positive a, 8, 1 call | <string 2> string 2, not positive a, 7, 1 call | " +
          "not a char sequence unassigned, not positive, 5, 1 call | " +
          "<other> other, not positive, 5, 1 call | NullPointerException",
          each(java21::contexts, "abcdefgh", "ab", 3, new StringBuilder("sb"), null));
    check("edge cases", "null selector | null selector | null selector", each(java21::edgeCases, 1, "", 1.5));
    check("without patterns", "yes | no | NullPointerException",
          each(java21::withoutPatterns, Java21FeaturesExample.Vote.YES, Java21FeaturesExample.Vote.NO, null));
    check("other top-level class", "negative | point | other",
          each(Java21Helper::describe,
               new Java21FeaturesExample.Point(-1, 0), new Java21FeaturesExample.Point(1, 0), "x"));

    System.out.println("\n--- Java 22 Features ---");
    var java22 = new Java22FeaturesExample();
    check("unnamed variables", "13 3 7", java22.unnamedVariables());
    check("unnamed patterns", "string s | int 2 | other | number | other",
          each(java22::unnamedPatterns,
               new Java22FeaturesExample.Pair("s", 1), new Java22FeaturesExample.Pair(1, 2),
               new Java22FeaturesExample.Pair(1, "x"), 5L, 1.5));

    System.out.println("\n--- Java 25 Features ---");
    check("constructors", "20, 14 10/4 2.5, 99, 0 spoofed, 5 spoofed, 7", Java25FeaturesExample.constructors());
    check("module imports", "class java.util.Date, 4, INFO", Java25FeaturesExample.moduleImports());
    // An inherited one runs with an instance of the launched class
    check("inherited instance main", "MainChild", Java25FeaturesExample.launch(MainChild.class));
    // Needs reflection, since an implicit classes cannot be referenced
    java.lang.reflect.Method main = Class.forName("Java25FeaturesExample2").getDeclaredMethod("main");
    main.setAccessible(true);
    main.invoke(null);

    if (failures > 0) {
      System.err.println("\n=== " + failures + " feature(s) failed! ===");
      System.exit(1);
    }
    System.out.println("\n=== All features work! ===");
  }

  static void check(String name, String expected, String result) {
    if (expected.equals(result)) System.out.println(name + ": " + result);
    else {
      failures++;
      System.err.println(name + " is wrong! got: " + result);
      System.err.println(name.replaceAll(".", " ") + "     expected: " + expected);
    }
  }

  @SafeVarargs
  static <T> String each(Function<T, String> function, T... values) {
    StringBuilder sb = new StringBuilder();
    for (T value : values) {
      if (sb.length() > 0) sb.append(" | ");
      try { sb.append(function.apply(value)); }
      catch (Exception e) { sb.append(e.getClass().getSimpleName()); }
    }
    return sb.toString();
  }
}
