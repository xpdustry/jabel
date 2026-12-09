# Jabel - Use modern Java 9-28 syntax when targeting Java 8

> Because life is too short to wait for your users to upgrade their Java!


## Motivation
While Java is evolving and introduces new language features, the majority of OSS libraries
are still using Java 8 as their target because it still dominates.

But since most of features after Java 8 did not require a change in the bytecode,
`javac` could emit Java 8 bytecode even when compiling Java 12 sources.


## How Jabel works
Although Jabel is a javac compiler plugin, it does not run any processing,
but instruments the Java compiler classes and makes it treat some new Java 9+ language features
as if they were supported in Java 8.

The result is a valid Java 8 bytecode for your switch expressions, `var` declarations,
and other features unavailable in Java 8.


## Why it works
The JVM has evolved a lot over the past years. However, most language features
that were added are simply a syntactic sugar. <br>
They do not require new bytecode, hence can be compiled to Java 8.

But since the Java language was always bound to the JVM development, new language features
require the same target as the JVM because they get released altogether.  

As previously described, Jabel makes the compiler think that certain features were developed
for Java 8, and removes the checks that would otherwise report them as invalid for the target.

It is important to understand that it will use the same desugaring code as for Java 9+ but won't change
the result's class file version, because the compilation phase will be done with a Java 8 target.


## Limitations
Please remember that Jabel is not magic! It does its best to adapt the syntax transformation, according to the currently used JDK. <br>
So yes, in specific cases, it is more efficient than the compiler, but most of the time, it's not as efficient as the JDK+JVM implementation. 


### Compatibility
Jabel has been tested with Oracle JDKs, on versions 8, 9, 12, 16, 17, 19, 21, 25 and 28 (EA). <br>
In the vast majority of cases, everything works correctly. However, if you encounter a problem with another version or JDK, feel free to [open an issue](https://github.com/xpdustry/jabel/issues/new).


### Records and sealed classes
Jabel keeps the `Record` and `PermittedSubclasses` attributes in the class files to help incremental compilation or whatever, for record patterns and exhaustive pattern-matching switches. But tools like Android's D8 or ASM8 cannot process them in a Java 8 class file. <br>
To ensure compatibility, the `renameAttributes` option will rename them, at the cost of a possibly corrupted attribute order and lost record component annotations, if a relocation tool like Shadow is used after compilation.

Moreover, a project without Jabel using another compiled with it cannot use some features like record patterns, because of unavailability of these for a Java 8 class file. <br>
And as the project probably does not want to be compatible with Java 8 for whatever reason, the `onlyAttributes` option will only enable this compatibility without all the syntax transformations that Jabel usually does.

To enable an option, use this snippet and replace `<option name>` with its name:
```gradle
compileJava.options.compilerArgs += "-Xplugin:jabel <option name>"
```


## How to use
### Gradle
Use the following snippet to add Jabel to your Gradle build:
```gradle
repositories {
    maven { url "https://maven.xpdustry.com/releases" }
}

dependencies {
    annotationProcessor "com.xpdustry:jabel:1.2.0"
}

compileJava {
    sourceCompatibility = 17 // for IDE support
    options.release = 8

    javaCompiler = javaToolchains.compilerFor {
        languageVersion = JavaLanguageVersion.of(17)
    }
    
    // Can be omitted on Java 14 and higher
    options.compilerArgs += "-Xplugin:jabel"
}
```

Short version:
```gradle
repositories { maven { url "https://maven.xpdustry.com/releases" } }
dependencies.annotationProcessor "com.xpdustry:jabel:1.2.0"
compileJava.options.release = 8
```

You can also force your tests to run with Java 8:
```gradle
compileTestJava {
    sourceCompatibility = targetCompatibility = 8
}

test {
    javaLauncher = javaToolchains.launcherFor {
        languageVersion = JavaLanguageVersion.of(8)
    }
}
```

Compile your project and verify that the result is still a valid Java 8 bytecode (52.0):
```shell
$ ./gradlew clean examples:run

> Task :compileJava
WARNING: A terminally deprecated method in sun.misc.Unsafe has been called
WARNING: sun.misc.Unsafe::staticFieldBase has been called by com.xpdustry.jabel.UnsafeUtils (./jabel/build/libs/jabel-1.2.0.jar)
WARNING: Please consider reporting this to the maintainers of class com.xpdustry.jabel.UnsafeUtils
WARNING: sun.misc.Unsafe::staticFieldBase will be removed in a future release

> Task :examples:compileJava
./jabel/examples/src/Java25FeaturesExample2.java:32: warning: [jabel] possible entry point cannot be adapted due to a signature duplication. 'Java25FeaturesExample2' cannot therefore be used as an entry point in a JVM below Java 25.
void main(String... args) {
     ^
1 warning

> Task :examples:run
=== Jabel Feature Examples ===

--- Java 9 Features ---
features: \[A][b] Hello c! used closed
module: descriptor 53, class 52

--- Java 10 Features ---
inferred types: [item0, item1, item2] 15

--- Java 11 Features ---
lambda parameters: helloworld 3

--- Java 14 Features ---
switch expressions: weekend | monday | day 2 | friday
switch statements: one, end | two | end
switch contexts: 15 | 25

--- Java 15 Features ---
text blocks: Hello\n  World\n|{"name": "test"}|space  \n|single line|a=1

--- Java 16 Features ---
records: Pair[first=a, second=1] Point[x=3, y=4] Person[name=bob, age=42] BOB 7 true true rejected x 1
records equality: TFFFFF -6600929 true true false cb 0.0m Primitives[z=true, b=1, s=2, c=c, i=3, l=4, f=NaN, d=0.0, str=s]
instanceof patterns: long HELLO | short 3 | positive 5 | other | list 2 | other | other

--- Java 17 Features ---
sealed and strictfp: circle, square, special rectangle, 7.5
preview pattern switch: string x | null | int 5 | other

--- Java 21 Features ---
enums: null, start | saturday | weekend | start | start | friday, weekday | weekday
strings: null or other | foo | long | b | empty 0 | null or other
integers: weekend | unknown | weekday | not a day
floats: weekend | unknown | 10.0 -1.0 | not a day
patterns: empty | short | long 7 | int 2 | Int | class String | ints 2 | strings 1 | IllegalArgumentException | null | other
record patterns: origin | far 5, null | point 3 | triangle 14 | line 56 | other | other named square4 | string+int | pair, other | pair, other | pair+any | string ab | monday | null | other
lazy enum initialized: false
record accessors: value 1, value 1, value 1 | wrapped negative, wrapped negative, wrapped negative | other, greater ab, other | other, other 0 abab, other
initializers: field 1 starting
contexts: <string 8> string 8, positive, 8, 1 call | <string 2> string 2, not positive, 7, 1 call | not a char sequence unassigned, not positive, 5, 1 call | <other> other, not positive, 5, 1 call | NullPointerException
without patterns: yes | no | NullPointerException
other top-level class: negative | point | other

--- Java 22 Features ---
unnamed variables: 13 3 7
unnamed patterns: string s | int 2 | other | number | other

--- Java 25 Features ---
constructors: 20, 14 10/4 2.5, 99, 0 spoofed, 5 spoofed, 7
module imports: class java.util.Date, 4, INFO
Bridged entry point
inherited instance main: MainChild
Implicit classes work!

=== All features work! ===

BUILD SUCCESSFUL in 18s
7 actionable tasks: 7 executed
```
