package com.xpdustry.jabel;

import java.util.HashMap;
import java.util.Map;

import com.sun.source.util.TaskEvent;
import com.sun.source.util.TaskListener;
import com.sun.tools.javac.code.*;
import com.sun.tools.javac.code.Symbol.*;
import com.sun.tools.javac.code.Type.ArrayType;
import com.sun.tools.javac.code.Type.MethodType;
import com.sun.tools.javac.tree.JCTree;
import com.sun.tools.javac.tree.JCTree.*;
import com.sun.tools.javac.tree.TreeInfo;
import com.sun.tools.javac.tree.TreeMaker;
import com.sun.tools.javac.util.*;


/**
 * Will adapts flexible entry points by creating a bridge.
 * These can be static or instance method, with or without arguments, and package-protected,
 * protected or public.
 * <p>
 * Some cases are limited, like a non-static main with arguments cannot be adapted,
 * because it can conflict with with the static one, by a signature duplication. <br>
 * Moreover, classes containing multiple entry points with ones that are private,
 * will not work properly on older JVMs. <br>
 * For example this code:
 * <pre>{@code
 * class Main {
 *   static void main() {}
 *   private static void main(String[] args) {}
 * }
 * }</pre>
 * The first main method will be selected by the Java 25's JVM, because the standard one is private,
 * whereas on an older JVM, an error will be displayed. <br>
 * And Jabel cannot create a bridge for the first one, because there would be a signature duplication
 * with the second declared main.
 */
public class FlexibleMainRetrofittingTaskListener implements TaskListener {
  // region compiler compatibility

  /** The Scope API is different below Java 9. */
  public static final boolean UNAVAILABLE;
  static {
    boolean b = false;
    try { b = Symbol.class.getMethod("members").getReturnType() == Scope.class; }
    catch (Exception ignored) {}
    UNAVAILABLE = b;
  }

  // end region
  // region listener

  protected final TreeMaker make;
  protected final Names names;
  protected final Symtab syms;
  protected final Types types;
  protected final Log log;
  protected final JCDiagnostic.Factory diagFactory;
  protected final Name main, args;
  protected final Type stringArray;
  protected final Map<JCClassDecl, JCMethodDecl> bridges = new HashMap<>();

  FlexibleMainRetrofittingTaskListener(Context context) {
    make = TreeMaker.instance(context);
    names = Names.instance(context);
    syms = Symtab.instance(context);
    types = Types.instance(context);
    log = Log.instance(context);
    diagFactory = JCDiagnostic.Factory.instance(context);
    main = names.fromString("main"); //syms.main;
    args = names.fromString("args");
    stringArray = new ArrayType(syms.stringType, syms.arrayClass);
  }

  @Override
  public void started(TaskEvent e) {
    // A new round of annotation processing, reuse same symbols
    if (e.getKind() != TaskEvent.Kind.ENTER) return;
    bridges.forEach((c, b) -> c.defs = List.filter(c.defs, b));
    bridges.clear();
  }

  @Override
  public void finished(TaskEvent e) {
    // The classes are completed, but not yet attributed
    if (UNAVAILABLE || e.getKind() != TaskEvent.Kind.ENTER) return;
    if (!(e.getCompilationUnit() instanceof JCCompilationUnit)) return;

    for (JCTree def : ((JCCompilationUnit)e.getCompilationUnit()).defs) {
      if (def instanceof JCClassDecl && ((JCClassDecl)def).sym != null)
        transformClass((JCClassDecl)def);
    }
  }

  public void transformClass(JCClassDecl tree) {
    ClassSymbol c = tree.sym;
    MethodSymbol main = findMain(c, true);

    if (main != null) {
      // An instance one with arguments cannot be bridged, even inherited
      if (!main.isStatic()) {
        if (isInstantiable(c)) warn(tree, main);
      // Make the existing one public
      } else if (main.owner == c) {
        main.flags_field = main.flags_field & ~Flags.PROTECTED | Flags.PUBLIC;
      }
      return;
    }

    main = findMain(c, false);
    // An inherited static main already has the bridge of its class
    if (main == null || main.isStatic() && main.owner != c) return;
    MethodSymbol other = getMain(c, true, true);
    if (other == null) {
      if (main.isStatic() || isInstantiable(c)) addBridge(tree, main);
    } else if ((other.flags() & Flags.SYNTHETIC) == 0) warn(tree, main); // Ignore existing bridges
  }

  /**
   * Finds the main method in the class, in its interfaces, then in its super class.
   * Ignores the private ones and existing bridges.
   */
  public MethodSymbol findMain(ClassSymbol c, boolean withArgs) {
    for (Type t = c.type; t.hasTag(TypeTag.CLASS); t = types.supertype(t)) {
      MethodSymbol main = getMain(t.tsym, withArgs, false);
      if (main != null) return main;
      for (Type i : types.closure(t)) {
        if (!i.isInterface()) continue;
        main = getMain(i.tsym, withArgs, false);
        if (main != null && (main.flags() & Flags.DEFAULT) != 0) return main;
      }
    }
    return null;
  }

  /** @param all include the private main and existing bridges. */
  public MethodSymbol getMain(TypeSymbol owner, boolean withArgs, boolean all) {
    for (Symbol s : owner.members().getSymbolsByName(main)) {
      if (!(s instanceof MethodSymbol)) continue;
      if (!all && (s.flags() & (Flags.PRIVATE | Flags.SYNTHETIC)) != 0) continue;
      if (!s.type.getReturnType().hasTag(TypeTag.VOID)) continue;
      List<Type> params = s.type.getParameterTypes();
      if (withArgs ? params.size() == 1 && types.isSameType(params.head, stringArray) : params.isEmpty())
        return (MethodSymbol)s;
    }
    return null;
  }

  public boolean isInstantiable(ClassSymbol c) {
    if ((c.flags() & (Flags.ABSTRACT | Flags.ENUM)) != 0) return false;
    for (Symbol s : c.members().getSymbolsByName(names.init)) {
      if (s.type.getParameterTypes().isEmpty() && (s.flags() & Flags.PRIVATE) == 0) return true;
    }
    return false;
  }

  public void addBridge(JCClassDecl tree, MethodSymbol method) {
    MethodSymbol bridge = new MethodSymbol(
      Flags.PUBLIC | Flags.STATIC | Flags.SYNTHETIC,
      main,
      new MethodType(List.of(stringArray), syms.voidType, List.of(syms.throwableType), syms.methodClass),
      tree.sym
    );
    VarSymbol param = new VarSymbol(Flags.PARAMETER, args, stringArray, bridge);
    param.pos = tree.pos; // Else Flow.AssignAnalyzer will not track it
    bridge.params = List.of(param);
    tree.sym.members().enter(bridge);

    make.at(tree.pos);
    JCMethodDecl def = make.MethodDef(
      bridge,
      make.Block(0, List.of(make.Exec(make.Apply(
        List.nil(),
        method.isStatic()
          ? make.Ident(main)
          : make.Select(
              make.NewClass(null, List.nil(), make.QualIdent(tree.sym), List.nil(), null),
              main
            ),
        List.nil()
      ))))
    );
    tree.defs = tree.defs.append(def);
    bridges.put(tree, def);
  }

  private void warn(JCClassDecl tree, MethodSymbol main) {
    log.report(diagFactory.warning(
      null,
      new DiagnosticSource(tree.sym.sourcefile, log),
      TreeInfo.diagnosticPositionFor(main, tree),
      "proc.messager",
      "[jabel] possible entry point cannot be adapted due to a signature duplication. '" +
      tree.name + "' cannot therefore be used as an entry point in a JVM below Java 25."
    ));
  }

  // end region
}
