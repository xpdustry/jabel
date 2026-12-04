package com.xpdustry.jabel;

import sun.misc.Unsafe;

import java.lang.invoke.*;
import java.lang.invoke.MethodHandles.Lookup;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.List;

import javax.lang.model.SourceVersion;

import com.sun.source.util.JavacTask;
import com.sun.source.util.Plugin;
import com.sun.tools.javac.api.BasicJavacTask;
import com.sun.tools.javac.code.*;
import com.sun.tools.javac.comp.*;
import com.sun.tools.javac.jvm.ClassReader;
import com.sun.tools.javac.jvm.ClassWriter;
import com.sun.tools.javac.model.JavacElements;
import com.sun.tools.javac.util.*;


@SuppressWarnings({"deprecation", "removal"})
public class JabelCompilerPlugin implements Plugin {
  static final Unsafe unsafe;

  // Init ASAP
  static {
    try {
      Field unsafeField = Unsafe.class.getDeclaredField("theUnsafe");
      unsafeField.setAccessible(true);
      unsafe = (Unsafe)unsafeField.get(null);
    } catch (Exception e) {
      throw new Error(e); // Make it important
    }

    openCompilerModule();
    forceSourceFeatures();
  }

  @Override
  public void init(JavacTask task, String... args) {
    Context context = ((BasicJavacTask)task).getContext();
    patchCachedFeatures(context);
    patchPreview(context);
    removePreviewWarnings(context);

    task.addTaskListener(new RecordsRetrofittingTaskListener(context));
    task.addTaskListener(new MatchExceptionRetrofittingTaskListener(context));
    task.addTaskListener(new SwitchRetrofittingTaskListener(context));
    task.addTaskListener(new FlexibleMainRetrofittingTaskListener(context));
    task.addTaskListener(new ModulesRetrofittingTaskListener(context, unsafe));
  }

  @Override
  public String getName() {
    return "jabel";
  }

  /** Make it auto starts on Java 14+. */
  @Override
  public boolean autoStart() {
    return true;
  }

  /** Play with the JVM to get access to the 'jdk.compiler' packages without '--add-opens' flags. =) */
  static void openCompilerModule() {
    try { Class.forName("java.lang.Module"); }
    catch (Exception e) { return; } // No modules on Java 8

    try {
      // Get the trusted lookup that ignores modules checks
      Field implLookupField = Lookup.class.getDeclaredField("IMPL_LOOKUP");
      Lookup trustedLookup = (Lookup)unsafe.getObject(Lookup.class, unsafe.staticFieldOffset(implLookupField));

      // Now use that trusted lookup to open packages
      Module compilerModule = ModuleLayer.boot().findModule("jdk.compiler")
                                         .orElseThrow(() -> new RuntimeException("jdk.compiler module not found!"));
      MethodHandle addOpens = trustedLookup.findVirtual(Module.class, "implAddOpens",
                                                        MethodType.methodType(void.class, String.class));
      for (String pkg : compilerModule.getPackages())
        addOpens.invokeExact(compilerModule, pkg);

    } catch (Throwable th) {
      // We can't always be lucky ¯\_(ツ)_/¯
      System.err.println("WARNING: Failed to open compiler packages!");
      System.err.println("WARNING: Please add the following arguments to the command:");
      for (String p : new String[] {"api", "code", "comp", "jvm", "main", "model", "parser", "platform", "resources",
                                    "tree", "util"})
        System.err.println("WARNING:   --add-opens=jdk.compiler/com.sun.tools.javac." + p + "=ALL-UNNAMED");
       throw th instanceof RuntimeException ? (RuntimeException)th : new RuntimeException(th);
    }
  }

  static void forceSourceFeatures() {
    // We cannot easily force features below Java 10.35
    try { Class.forName("com.sun.tools.javac.code.Source$Feature"); }
    catch (Throwable ignored) { return; }

    try {
      long offset = unsafe.objectFieldOffset(Source.Feature.class.getDeclaredField("minLevel"));
      List<String> blacklist = Arrays.asList(
        "REDUNDANT_STRICTFP", // Just a warning
        "STRING_TEMPLATES",   // Appeared on Java 21 and removed on Java 23 because of a confusing design
        "VALUE_CLASSES"       // Not possible on Java 28 as it changes the == operator
      );

      // We don't care, just enable everything except few ones
      for (Source.Feature feat : Source.Feature.values()) {
        if (blacklist.contains(feat.name())) continue;
        // Special case to not allow '_' being a referenceable name
        if (feat.name().equals("UNDERSCORE_IDENTIFIER"))
          unsafe.putObject(feat, offset, Source.JDK9);
        else if (((Source)unsafe.getObject(feat, offset)).ordinal() > Source.JDK8.ordinal())
          unsafe.putObject(feat, offset, Source.JDK8);
      }
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  /**
   * Several compiler components cache {@link Source.Feature#allowedInSource()} results. <br>
   * Since these objects may be created <em>before</em> Jabel,
   * this method will try to force all {@code allow*} fields to {@code true}.
   */
  static void patchCachedFeatures(Context context) {
    List<Object> comps = new ArrayList<>(Arrays.asList(
      Attr.instance(context),
      Check.instance(context),
      Resolve.instance(context)
    ));
    if (SourceVersion.latest().ordinal() >= 10) comps.addAll(Arrays.asList(
      Modules.instance(context),
      ClassReader.instance(context),
      JavacElements.instance(context)
    ));

    for (Object comp : comps) {
      for (Field f : comp.getClass().getDeclaredFields()) {
        if (Modifier.isStatic(f.getModifiers())) continue;
        if (f.getType() != boolean.class || !f.getName().startsWith("allow")) continue;
        unsafe.putBoolean(comp, unsafe.objectFieldOffset(f), true);
      }
    }
  }

  @SuppressWarnings("unchecked")
  static void removePreviewWarnings(Context context) {
    try {
      Log.instance(context).new DiscardDiagnosticHandler() {
        @Override
        public void report(JCDiagnostic diag) {
          String code = diag.getCode();
          if (code.startsWith("compiler.warn.preview") || code.startsWith("compiler.note.preview")) return;
          prev.report(diag);
        }
      };
    } catch (LinkageError e) {
      // DiagnosticHandler#report() is final on Java 26+, so suppress linting instead
      try {
        Lint lint = Lint.instance(context);
        lint.isSuppressed(Lint.LintCategory.PREVIEW); // Force lazy initialization of its values
        long offset = unsafe.objectFieldOffset(Lint.class.getDeclaredField("suppressedValues"));
        ((Set<Lint.LintCategory>)unsafe.getObject(lint, offset)).add(Lint.LintCategory.PREVIEW);
      } catch (Exception ignored) {
        System.err.println("WARNING: Failed to suppress preview warnings. "
                         + "Do not worry if you see weird messages.");
      }
    }
  }

  static boolean patchPreview(Context context) {
    try { Class.forName("com.sun.tools.javac.code.Preview"); }
    catch (Throwable ignored) { return false; } // The class doesn't exist below Java 11.10

    try {
      // Enable preview features
      long offset = unsafe.objectFieldOffset(Preview.class.getDeclaredField("enabled"));
      unsafe.putBoolean(Preview.instance(context), offset, true);
    } catch (Exception ignored) {
      System.err.println("WARNING: Failed to force enable preview features.");
      return false;
    }

    String source = Source.DEFAULT.name;
    // Disable preview for TypeEnter, to avoid an implicit StringTemplate import on Java 21-23
    if (source.equals("21") || source.equals("22") || source.equals("23")) {
      try {
        Symtab.class.getDeclaredField("stringTemplateType"); // Simple check
        long offset = unsafe.objectFieldOffset(TypeEnter.class.getDeclaredField("preview"));
        unsafe.putObject(TypeEnter.instance(context), offset, Preview.instance(new Context()));
      } catch (Exception ignored) {}
    }

    // Disable preview for ClassWriter, to not write the flag
    try {
      long offset = unsafe.objectFieldOffset(ClassWriter.class.getDeclaredField("preview"));
      unsafe.putObject(ClassWriter.instance(context), offset, Preview.instance(new Context()));
    } catch (Exception ignored) {
      System.err.println("WARNING: Failed to suppress preview flag in class files. "
                       + "Preview features will need to be enabled when running program.");
    }

    return true;
  }
}
