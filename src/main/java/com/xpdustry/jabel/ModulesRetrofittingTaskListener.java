package com.xpdustry.jabel;

import sun.misc.Unsafe;

import java.util.Map;

import javax.lang.model.SourceVersion;
import javax.tools.*;

import com.sun.source.util.TaskEvent;
import com.sun.source.util.TaskListener;
import com.sun.tools.javac.code.*;
import com.sun.tools.javac.code.Symbol.ModuleSymbol;
import com.sun.tools.javac.comp.Resolve;
import com.sun.tools.javac.jvm.ClassWriter;
import com.sun.tools.javac.jvm.Target;
import com.sun.tools.javac.main.Arguments;
import com.sun.tools.javac.main.DelegatingJavaFileManager;
import com.sun.tools.javac.parser.ParserFactory;
import com.sun.tools.javac.platform.PlatformDescription;
import com.sun.tools.javac.resources.CompilerProperties.Errors;
import com.sun.tools.javac.util.*;


public class ModulesRetrofittingTaskListener implements TaskListener {
  public static final boolean UNAVAILABLE = SourceVersion.latest().ordinal() < 9;

  protected final Unsafe unsafe;
  protected final Symtab syms;
  protected final Names names;
  protected final Target target;
  protected final ClassWriter writer;
  protected final JavaFileManager files;
  protected final Arguments args;
  protected final ModuleFinder finder;
  protected final PlatformDescription release;

  public ModulesRetrofittingTaskListener(Context context, Unsafe unsafe) {
    this.unsafe = unsafe;
    syms = Symtab.instance(context);
    names = Names.instance(context);
    target = Target.instance(context);
    writer = ClassWriter.instance(context);
    files = context.get(JavaFileManager.class);
    args = UNAVAILABLE ? null : Arguments.instance(context);
    finder = UNAVAILABLE ? null : ModuleFinder.instance(context);
    release = UNAVAILABLE ? null : context.get(PlatformDescription.class);

    // The modules already work with a newer source level
    if (UNAVAILABLE || Source.toSourceVersion(Source.instance(context)).ordinal() >= 9) return;
    // Does not work properly on Java 9 due to sym files
    if (SourceVersion.latest().ordinal() < 10) {
      setField(Resolve.instance(context), "allowModules", false);
      // There is no Source.Feature, so the parser needs another source level
      if (!isModular()) setField(ParserFactory.instance(context), "source", Source.DEFAULT);
      else Log.instance(context).error(Errors.ProcMessager("[jabel] modules are not supported with JDK 9"));
    } else {
      enableModules();
      findModules();
    }
  }

  @Override
  public void started(TaskEvent e) {
    if (e.getKind() != TaskEvent.Kind.GENERATE) return;
    // Keep module descriptor at Java 9 minimum
    boolean descriptor = e.getTypeElement().getSimpleName().contentEquals("module-info");
    Target version = descriptor && target.compareTo(Target.JDK1_9) < 0 ? Target.JDK1_9 : target;
    setField(writer, "target", version);
  }

  @Override
  public void finished(TaskEvent e) {}

  /** Completes {@code java.base} module. */
  public void enableModules() {
    if (syms.java_base != syms.noModule) return;
    ModuleSymbol base = syms.enterModule(names.java_base);
    setField(syms, "noModule", base); // Not used anymore
    base.module_info.owner = (Symbol)(Object)syms.java_base;
    syms.java_base.name = base.name;
    syms.java_base.completer = base.completer;
    syms.java_base.module_info = base.module_info;
    this.<Map<Name, ModuleSymbol>>getField(syms, "modules").put(base.name, syms.java_base);
  }

  public boolean isModular() {
    return args.getFileObjects().stream()
               .anyMatch(f -> f.isNameCompatible("module-info", JavaFileObject.Kind.SOURCE));
  }

  public void findModules() {
    // Avoid classes to be sorted by module next run
    //TODO: is reverting feature, after compilation, enough?
    if (release != null) {
      setField(release, "sourceVersion", "7");
      setField(files, DelegatingJavaFileManager.class, "releaseFM", release.getFileManager());
    }

    //TODO: handle the --module-path argument too?
    finder.findModule(syms.java_base);
    for (ModuleSymbol m : syms.getAllModules())
      finder.findModule(m).classLocation = StandardLocation.PLATFORM_CLASS_PATH;
  }

  @SuppressWarnings({"unchecked", "removal"})
  <T> T getField(Object obj, String name) {
    return (T)unsafe.getObject(obj, getOffset(obj.getClass(), name));
  }

  void setField(Object obj, String name, Object value) {
    setField(obj, obj.getClass(), name, value);
  }

  @SuppressWarnings("removal")
  void setField(Object obj, Class<?> owner, String name, Object value) {
    long offset = getOffset(owner, name);
    if (value instanceof Boolean) unsafe.putBoolean(obj, offset, (boolean)value);
    else unsafe.putObject(obj, offset, value);
  }

  @SuppressWarnings("removal")
  long getOffset(Class<?> owner, String name) {
    try { return unsafe.objectFieldOffset(owner.getDeclaredField(name)); }
    catch (NoSuchFieldException e) { throw new RuntimeException("[jabel] Failed to enable modules", e); }
  }
}
