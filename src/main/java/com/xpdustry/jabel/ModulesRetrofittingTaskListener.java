package com.xpdustry.jabel;

import java.lang.invoke.*;
import java.lang.invoke.MethodHandles.Lookup;
import java.util.HashSet;
import java.util.Map;

import javax.lang.model.SourceVersion;
import javax.tools.*;

import com.sun.source.util.TaskEvent;
import com.sun.source.util.TaskListener;
import com.sun.tools.javac.code.*;
import com.sun.tools.javac.code.Symbol.ModuleSymbol;
import com.sun.tools.javac.comp.Modules;
import com.sun.tools.javac.comp.Resolve;
import com.sun.tools.javac.jvm.ClassReader;
import com.sun.tools.javac.jvm.ClassWriter;
import com.sun.tools.javac.jvm.Target;
import com.sun.tools.javac.main.Arguments;
import com.sun.tools.javac.model.JavacElements;
import com.sun.tools.javac.parser.ParserFactory;
import com.sun.tools.javac.resources.CompilerProperties.Errors;
import com.sun.tools.javac.util.*;


public class ModulesRetrofittingTaskListener implements TaskListener {
  public static final boolean UNAVAILABLE = SourceVersion.latest().ordinal() < 9;

  protected final Symtab syms;
  protected final Names names;
  protected final Target target;
  protected final ClassReader reader;
  protected final ClassWriter writer;
  protected final ModuleFinder finder;

  public ModulesRetrofittingTaskListener(Context context) {
    syms = Symtab.instance(context);
    names = Names.instance(context);
    target = Target.instance(context);
    reader = ClassReader.instance(context);
    writer = ClassWriter.instance(context);
    finder = UNAVAILABLE ? null : ModuleFinder.instance(context);

    // The modules already work with a newer source level
    if (UNAVAILABLE || Source.toSourceVersion(Source.instance(context)).ordinal() >= 9) return;
    // Allows modules syntax just on the parser
    UnsafeUtils.set(ParserFactory.instance(context), "source", Source.lookup("9"));

    // Not enabled for a project without descriptor
    if (Arguments.instance(context).getFileObjects().stream()
                 .noneMatch(f -> f.isNameCompatible("module-info", JavaFileObject.Kind.SOURCE))) {
      UnsafeUtils.set(Modules.instance(context), "allowModules", false);
      UnsafeUtils.set(Resolve.instance(context), "allowModules", false);
      UnsafeUtils.set(JavacElements.instance(context), "allowModules", false);
      importModules();
    // JDK 9 cannot read the sym files with modules
    } else if (SourceVersion.latest().ordinal() == 9) {
      Log.instance(context).error(Errors.ProcMessager("[jabel] modules are not supported with JDK 9"));
    } else {
      enableModules();
      findModules();
    }
  }

  @Override
  public void started(TaskEvent e) {
    if (UNAVAILABLE || e.getKind() != TaskEvent.Kind.GENERATE) return;
    // Keep module descriptor at Java 9 minimum
    boolean descriptor = e.getTypeElement().getSimpleName().contentEquals("module-info");
    Target version = descriptor && target.compareTo(Target.JDK1_9) < 0 ? Target.JDK1_9 : target;
    UnsafeUtils.set(writer, "target", version);
  }

  @Override
  public void finished(TaskEvent e) {}

  /** Populates modules. */
  public void importModules() {
    finder.findModule(syms.enterModule(names.java_base)); // Finds all the modules of the JDK
    syms.noModule.readModules = new HashSet<>(syms.getAllModules());
    // Skips modules annotations
    Map<Name, Object> readers = UnsafeUtils.get(reader, "attributeReaders");
    Object annotations = readers.remove(names.RuntimeVisibleAnnotations);
    try {
      for (ModuleSymbol m : syms.noModule.readModules) {
        m.completer = Symbol.Completer.NULL_COMPLETER;
        finder.findModule(m).module_info.complete();
        m.module_info.owner = (Symbol)(Object)syms.noModule; // Where to find its annotations
      }
    } finally {
      readers.put(names.RuntimeVisibleAnnotations, annotations);
    }
    UnsafeUtils.<Map<Name, ModuleSymbol>>get(syms, "modules")
               .put(syms.java_base.name, syms.enterModule(names.java_base));
  }

  /** Completes the {@code java.base} module. */
  public void enableModules() {
    ModuleSymbol base = syms.enterModule(names.java_base);
    UnsafeUtils.set(syms, "noModule", base); // Not used anymore
    base.module_info.owner = (Symbol)(Object)syms.java_base;
    syms.java_base.name = base.name;
    syms.java_base.completer = base.completer;
    syms.java_base.module_info = base.module_info;
    UnsafeUtils.<Map<Name, ModuleSymbol>>get(syms, "modules").put(base.name, syms.java_base);
  }

  public void findModules() {
    //TODO: handle the --module-path argument too?
    finder.findModule(syms.java_base);
    for (ModuleSymbol m : syms.getAllModules())
      finder.findModule(m).classLocation = StandardLocation.PLATFORM_CLASS_PATH;
  }

  /** Play with the JVM to get access to the 'jdk.compiler' packages without '--add-opens' flags. =) */
  public static void openCompilerModule() {
    if (UNAVAILABLE) return;

    try {
      // Get the trusted lookup that ignores modules checks
      Lookup trustedLookup = UnsafeUtils.get(Lookup.class, "IMPL_LOOKUP");
      // Now use that trusted lookup to open packages
      Module compilerModule = ModuleLayer.boot().findModule("jdk.compiler")
                                         .orElseThrow(() -> new RuntimeException("jdk.compiler module not found!"));
      //TODO: just allow jabel?
      Module jabelModule = ModulesRetrofittingTaskListener.class.getModule();
      MethodHandle addOpens = trustedLookup.findVirtual(
        Module.class,
        "implAddOpens",
        MethodType.methodType(void.class, String.class, Module.class)
      );
      for (String pkg : compilerModule.getPackages())
        addOpens.invokeExact(compilerModule, pkg, jabelModule);

    } catch (Throwable th) {
      // We can't always be lucky ¯\_(ツ)_/¯
      System.err.println("WARNING: Failed to open compiler packages!");
      System.err.println("WARNING: Please add the following arguments to the command:");
      for (String p : new String[] {"api", "code", "comp", "jvm", "main", "model", "parser", "resources",
                                    "tree", "util"})
        System.err.println("WARNING:   --add-opens=jdk.compiler/com.sun.tools.javac." + p + "=ALL-UNNAMED");
      throw th instanceof RuntimeException ? (RuntimeException)th : new RuntimeException(th);
    }
  }
}
