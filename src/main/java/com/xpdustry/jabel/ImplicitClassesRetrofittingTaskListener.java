package com.xpdustry.jabel;

import com.sun.source.util.TaskEvent;
import com.sun.source.util.TaskListener;
import com.sun.tools.javac.code.*;
import com.sun.tools.javac.code.Symbol.PackageSymbol;
import com.sun.tools.javac.tree.JCTree;
import com.sun.tools.javac.tree.JCTree.*;
import com.sun.tools.javac.tree.TreeMaker;
import com.sun.tools.javac.util.*;


/**
 * Because implicit classes import the {@code java.base} module, and modules are not yet supported,
 * we need to convert it by adding star import of all exported and existing packages.
 */
public class ImplicitClassesRetrofittingTaskListener implements TaskListener {
  protected final TreeMaker make;
  protected final Names names;
  protected final Symtab syms;
  protected List<PackageSymbol> javaBasePackages;

  ImplicitClassesRetrofittingTaskListener(Context context) {
    make = TreeMaker.instance(context);
    names = Names.instance(context);
    syms = Symtab.instance(context);
  }

  @Override
  public void started(TaskEvent e) {
    if (e.getKind() != TaskEvent.Kind.ENTER) return;
    if (!(e.getCompilationUnit() instanceof JCCompilationUnit)) return;
    JCCompilationUnit jcu = (JCCompilationUnit)e.getCompilationUnit();

    for (JCTree def : jcu.defs) {
      if (def instanceof JCSkip) return; // Already done
      if (!(def instanceof JCClassDecl)) continue;
      if ((((JCClassDecl)def).mods.flags & Flags.IMPLICIT_CLASS) == 0) continue; // Not implicit
      injectJavaBaseImports(jcu);
      return;
    }
  }

  @Override
  public void finished(TaskEvent e) {}

  @SuppressWarnings("unchecked")
  public void injectJavaBaseImports(JCCompilationUnit jcu) {
    if (javaBasePackages == null) javaBasePackages = getJavaBasePackages();
    // Duplicate imports are not important. The empty declaration avoids the module import
    make.at(jcu.pos);
    jcu.defs = ((List<JCTree>)(List<?>)makeStarImports(javaBasePackages)).append(make.Skip()).appendList(jcu.defs);
  }

  /** @return the list of packages that are exported by the {@code java.base} modules. */
  public List<PackageSymbol> getJavaBasePackages() {
    // Since modules are not enabled and initialized, {@code syms.java_base.exports} is not populated
    return ModuleLayer.boot().findModule("java.base").map(mod ->
      mod.getPackages().stream()
         .filter(mod::isExported)
         .map(p -> syms.enterPackage(syms.java_base, names.fromString(p)))
         .filter(p -> {
           try { p.complete(); }
           catch (Exception ignored) {}
           return p.exists();
         }).collect(List.collector())
    ).orElse(List.nil());
  }

  public List<JCImport> makeStarImports(List<PackageSymbol> packages) {
    List<JCImport> imports = List.nil();
    for (PackageSymbol pkg : packages)
      imports = imports.append(make.Import(make.Select(make.QualIdent(pkg), names.asterisk), false));
    return imports;
  }
}
