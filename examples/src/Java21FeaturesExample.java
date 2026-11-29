// Examples made by Claude Opus 4.5

/**
 * Examples of Java 21 features with manual desugaring: <br>
 *
 * <strong>CASE_NULL</strong>
 *
 * <pre>
 * // Source (Java 21+):
 * switch (str) {
 *     case null -&gt; "null";
 *     case "a" -&gt; "A";
 *     default -&gt; "other";
 * }
 *
 * // Decompiled (Java 8):
 * switch (str == null ? -1 : str.equals("a") ? 0 : 1) {
 *     case -1: return "null";
 *     case 0: return "A";
 *     default: return "other";
 * }
 * </pre>
 * <p>
 * <strong>PATTERN_SWITCH</strong>
 *
 * <pre>
 * // Source (Java 21+):
 * switch (obj) {
 *     case String s -&gt; s.length();
 *     case Integer i -&gt; i;
 *     default -&gt; 0;
 * }
 *
 * // Decompiled (Java 8):
 * switch (Objects.requireNonNull(obj) instanceof String ? 0 : obj instanceof Integer ? 1 : 2) {
 *     case 0: {
 *         String s = (String) obj;
 *         return s.length();
 *     }
 *     case 1: {
 *         Integer i = (Integer) obj;
 *         return i;
 *     }
 *     default: return 0;
 * }
 * </pre>
 * <p>
 * <strong>RECORD_PATTERNS</strong>
 *
 * <pre>
 * // Source (Java 21+):
 * if (obj instanceof Point(int x, int y)) {
 *     return x + y;
 * }
 *
 * // Decompiled (Java 8):
 * if (obj instanceof Point) {
 *     Point p = (Point) obj;
 *     int x, y;
 *     try {
 *         x = p.x();
 *         y = p.y();
 *     } catch (Throwable t) {
 *         throw new RuntimeException(t.toString(), t);
 *     }
 *     return x + y;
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
 *     CharSequence cs = str;
 * }
 * </pre>
 */
public class Java21FeaturesExample {
    public enum InitDeadlockTest {
        START, END;

        static final String MSG = describe(START);

        static String describe(InitDeadlockTest dz) {
            return switch (dz) {
                case START -> "starting";
                case END -> "ending";
                case null -> "unknown";
            };
        }
    }

    enum Day {
        MON, TUE, WED, THU, FRI, SAT, SUN
    }

    sealed interface Geometry permits Point, Triangle, Shape {
    }

    record Point(int x, int y) implements Geometry {
    }

    record Triangle(Point a, Point b, Point c) implements Geometry {
    }

    record Shape(String name, Triangle triangle) implements Geometry {
    }

    record Checked(int value) {
        public int value() {
            if (value < 0) throw new IllegalStateException("negative");
            return value;
        }
    }

    class Builder {
        public int n = InitDeadlockTest.START.ordinal();

        public Builder build(Object o) {
            n++;
            return this;
        }
    }

    String enumWithNull(Day day) {
        return switch (day) {
            case SAT, Day.SUN -> "weekend";
            case null -> "<unknown>";
            case MON, TUE, WED, THU, FRI -> "weekday";
        };
    }

    String enumWithNullAndPattern(Day day) {
        return switch (day) {
            case SAT, Day.SUN -> "weekend";
            case null -> "<unknown>";
            case MON, TUE, WED, THU, FRI -> "weekday";
            case Day d -> "not possible: " + d;
        };
    }

    String numberWithNull(Float day) {
        return switch (day) {
            case 6f, 7f -> "weekend";
            case null -> "<unknown>";
            case 1f, 2f, 3f, 4f, 5f -> "weekday";
            case Float f when f < 0 -> (day = 10f) + " ";
            default -> "<not a day>";
        };
    }

    String number(Float day) {
        return switch (day) {
            case 6f, 7f -> "weekend";
            case 1f, 2f, 3f, 4f, 5f -> "weekday";
            default -> "<not a day>";
        };
    }

    String classicWithNull(Integer day) {
        return switch (day) {
            case 6, 7 -> "weekend";
            case null -> "<unknown>";
            case 1, 2, 3, 4, 5 -> "weekday";
            default -> "<not a day>";
        };
    }

    String caseNull(String input) {
        return switch (input) {
            case "hello" -> "hello";
            case null -> "null";
            default -> "other";
        };
    }

    String caseNullWithDefault(String input) {
        return switch (input.toString()) {
            case "specific" -> "specific";
            case null, default -> "null or default";
        };
    }

    String mixedCaseType(Object msg) {
        String v;
        switch (msg) {
            case Day.MON:
                v = "Monday?";
                break;
            case Point(int x, int y) when x > 100:
                v = "Far away at " + x + "," + y;
            case null:
                throw new RuntimeException();
            case String s:
                v = "Message: " + s;
            default:
                v = "Other";
        }
        return v;
    }

    String patternSwitch(Object obj) {
        return switch (obj) {
            case String s -> "String: " + s;
            case Integer i -> "Integer: " + i;
            default -> throw new IllegalArgumentException(obj.toString());
        };
    }

    String patternSwitchClass(Object obj) {
        return switch (obj) {
            case Class<?> c when c == Integer.class -> "Int";
            case Class<?> c -> "Class: " + c.getName();
            default -> throw new IllegalArgumentException(obj.toString());
        };
    }

    String patternSwitchVariable(Object obj) {
        String var = "ignored part:" + switch (obj) {
            case String s -> var = "String: " + s;
            case null -> var = "null";
            case Integer i -> var = "Integer: " + i;
            default -> var = "Other";
        };
        var.toString(); // fake a use to avoid optimizations
        return var;
    }

    String patternSwitchWithGuard(Object obj) {
        return (switch (obj) {
            case String s when s.isEmpty() -> "empty";
            case String s when s.length() < 5 -> "short";
            case Integer i -> "int";
            case String s when s.length() > 3 && s.startsWith("a") -> "long-a";
            case String[] s -> "string list";
            case String s -> s;
            case int[] i -> "int list";
            default -> "not a string";
        }).trim();
    }

    String patternSwitchExpressionWithGuard(Object obj) {
        String var;
        switch (obj) {
            case String s when s.isEmpty() -> var = "empty";
            case String s when s.length() < 5 -> var = "short";
            case Integer i -> var = "int";
            case String s -> var = "long";
            default -> var = "not a string";
        }
        var.toString(); // fake a use to avoid optimizations
        return var;
    }

    String patternSwitchStatement(Object obj) {
        String result;
        switch (obj) {
            case String s:
                result = "String: " + s;
                break;
            case Integer i:
                result = "Int: " + i;
                break;
            default:
                result = "Other";
                break;
        }
        return result;
    }

    int switchYield(Object obj) {
        return switch (obj) {
            case String s -> {
                int len = s.length();
                yield len * 2;
            }
            case Integer i -> {
                yield i + 1;
            }
            default -> 0;
        };
    }

    String nestedSwitch(Object outer, Object inner) {
        return switch (outer) {
            case String s -> switch (inner) {
                case Integer i -> "String+Int: " + s + i;
                default -> switch (inner) {
                    case Float f -> "String+Float: " + s + f;
                    default -> "String+Other";
                };
            };
            case Integer i -> "int";
            default -> "Other";
        };
    }

    int inMethod(Object obj) {
        return new Builder().build(1).build(switch (obj) {
            case String s when s.length() > 5 -> s.length() - 5;
            case String s -> s.length();
            case Integer i -> i;
            default -> obj.hashCode();
        }).build(4).n;
    }

    void switchInIf(Object obj) {
        if (switch (obj) {
            case null -> -1;
            case String s when s.length() > 5 -> s.length() - 5;
            case String s -> s.length();
            case Integer i -> i;
            default -> obj.hashCode();
        } > 0) {
            System.out.println("Working");
        }
    }

    // Record patterns in instanceof
    void recordPatternInstanceof(Object obj) {
        if (obj instanceof Point(int x, int y)) {
            System.out.println(x + y);
        } else if (obj instanceof Shape(String name, Triangle triangle) && name.equals("line")) {
            System.out.println("A line cannot be a triangle!");
        }
    }

    void nestedRecordPattern(Object obj) {
        if (obj instanceof Shape(var name, Triangle(var p, Point(int bx, int by), Point(int cx, int cy)))) {
            System.out.println("Shape " + name + ": " +
                    "(" + p.x() + "," + p.y() + "), (" + bx + "," + by + "), (" + cx + "," + cy + ")");
        }
    }

    int recordPatternSwitchStatement(Geometry obj) {
        return switch (obj) {
            case Point(int x, int y) when x == 0 && y == 0: {
                yield 0;
            }
            case Point(int x, int y):
                yield x + y;
            case Triangle(Point p, Point(int bx, int by), Point(int cx, int cy)): {
                int sum = p.x() * p.y();
                sum += bx * by;
                sum += cx * cy;
                yield sum;
            }
            case Shape s:
                yield 0;
            // No default case since class is sealed.
        };
    }

    String recordPatternAccessor(Object obj) {
        try {
            return obj instanceof Checked(int v) ? "value " + v : "other";
        // It is not possible to reference or catch it, as it doesn't exists at all bellow Java 21
        /*} catch (MatchException e) {
          return "MatchException!!" + e.toString();
        */
        } catch (IllegalStateException | IllegalArgumentException e) {
            // Never, the exception is wrapped
            return "not wrapped: " + e;
        } catch (RuntimeException e) {
            return e.getClass().getSimpleName() + ": " + e.getMessage();
        }
    }

    void unconditionalPattern(String str) {
        // Unconditional pattern - String is always a CharSequence (for non-null)
        if (str instanceof CharSequence cs) {
            System.out.println(cs.length());
        }
    }

    // Unconditional with inferred type
    <T> void unconditionalPatternObject(T str) {
        if (str instanceof Shape o) {
            System.out.println(o.hashCode());
        }
    }
}
