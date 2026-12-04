package com.xpdustry.jabel;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.List;
import java.util.stream.Collectors;

import javax.lang.model.SourceVersion;

import com.sun.source.util.TaskEvent;
import com.sun.source.util.TaskListener;
import com.sun.tools.javac.code.*;
import com.sun.tools.javac.comp.*;
import com.sun.tools.javac.jvm.ClassReader;
import com.sun.tools.javac.jvm.ClassWriter;
import com.sun.tools.javac.model.JavacElements;
import com.sun.tools.javac.util.*;


public class FeaturesRetrofittingTaskListener implements TaskListener {
  /** We cannot easily force features below Java 10.35 */
  public static final boolean UNAVAILABLE;
  static {
    boolean b = false;
    try { Class.forName("com.sun.tools.javac.code.Source$Feature"); }
    catch (ClassNotFoundException ignored) { b = true; }
    UNAVAILABLE = b;
  }

  /** Several compilations can run at the same time. */
  public static final String RUNNING = "jabel.running", LEVELS = "jabel.levels";

  public FeaturesRetrofittingTaskListener(Context context) {
    patchCachedFeatures(context);
    patchPreview(context);
    removePreviewWarnings(context);
  }

  @Override
  public void started(TaskEvent e) {
    if (UNAVAILABLE || e.getKind() != TaskEvent.Kind.COMPILATION) return;
    forceSourceFeatures();
  }

  @Override
  public void finished(TaskEvent e) {
    if (UNAVAILABLE || e.getKind() != TaskEvent.Kind.COMPILATION) return;
    restoreSourceFeatures();
  }

  public void forceSourceFeatures() {
    List<String> blacklist = Arrays.asList(
      "REDUNDANT_STRICTFP", // Just a warning
      "STRING_TEMPLATES",   // Appeared on Java 21 and removed on Java 23 because of a confusing design
      "VALUE_CLASSES"       // Not possible on Java 28 as it changes the == operator
    );

    synchronized (Source.Feature.class) {
      int running = Integer.getInteger(RUNNING, 0);
      System.setProperty(RUNNING, String.valueOf(running + 1));
      if (running > 0) return; // Already done
      // Snapshot the features
      System.setProperty(LEVELS, Arrays.stream(Source.Feature.values())
                                       .map(f -> UnsafeUtils.<Source>get(f, "minLevel").name)
                                       .collect(Collectors.joining(",")));

      // We don't care, just enable everything except few ones
      for (Source.Feature feat : Source.Feature.values()) {
        if (blacklist.contains(feat.name())) continue;
        // Special cases to not allow '_' being a referenceable name, and to not apply modules to other compilations
        if (feat.name().equals("UNDERSCORE_IDENTIFIER") || feat.name().equals("MODULES"))
          UnsafeUtils.set(feat, "minLevel", Source.JDK9);
        else if (UnsafeUtils.<Source>get(feat, "minLevel").ordinal() > Source.JDK8.ordinal())
          UnsafeUtils.set(feat, "minLevel", Source.JDK8);
      }
    }
  }

  public void restoreSourceFeatures() {
    synchronized (Source.Feature.class) {
      int running = Integer.getInteger(RUNNING, 1) - 1;
      System.setProperty(RUNNING, String.valueOf(running));
      if (running > 0) return; // Still needed
      String[] levels = System.getProperty(LEVELS).split(",");
      // Restore snapshot
      for (Source.Feature feat : Source.Feature.values())
        UnsafeUtils.set(feat, "minLevel", Source.lookup(levels[feat.ordinal()]));
    }
  }

  /**
   * Several compiler components cache {@link Source.Feature#allowedInSource()} results. <br>
   * Since these objects may be created <em>before</em> Jabel,
   * this method will try to force all {@code allow*} fields to {@code true}.
   */
  public void patchCachedFeatures(Context context) {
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
        UnsafeUtils.set(comp, f.getName(), true);
      }
    }
  }

  public void patchPreview(Context context) {
    try { Class.forName("com.sun.tools.javac.code.Preview"); }
    catch (Throwable ignored) { return; } // The class doesn't exist below Java 11.10

    // Enable preview features
    try { UnsafeUtils.set(Preview.instance(context), "enabled", true); }
    catch (Exception ignored) {
      System.err.println("WARNING: Failed to force enable preview features.");
      return;
    }

    // Disable preview for TypeEnter, to avoid an implicit StringTemplate import on Java 21-23
    try {
      Symtab.class.getDeclaredField("stringTemplateType"); // Little check
      UnsafeUtils.set(TypeEnter.instance(context), "preview", Preview.instance(new Context()));
    } catch (Exception ignored) {}

    // Disable preview for ClassWriter, to not write the preview flag
    try { UnsafeUtils.set(ClassWriter.instance(context), "preview", Preview.instance(new Context())); }
    catch (Exception ignored) {
      System.err.println("WARNING: Failed to suppress preview flag in class files. "
                       + "Preview features will need to be enabled when running program.");
    }
  }

  public void removePreviewWarnings(Context context) {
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
        lint.isSuppressed(Lint.LintCategory.PREVIEW); // Force lazy initialization
        UnsafeUtils.<Set<Lint.LintCategory>>get(lint, "suppressedValues").add(Lint.LintCategory.PREVIEW);
      } catch (Exception ignored) {
        System.err.println("WARNING: Failed to suppress preview warnings. "
                         + "Do not worry if you see weird messages.");
      }
    }
  }
}
