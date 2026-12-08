package com.xpdustry.jabel;

import java.lang.reflect.Method;
import java.util.*;
import java.util.function.Predicate;

import javax.tools.JavaFileObject;

import com.sun.source.tree.*;
import com.sun.source.util.TaskEvent;
import com.sun.source.util.TaskListener;
import com.sun.tools.javac.code.*;
import com.sun.tools.javac.code.Symbol.*;
import com.sun.tools.javac.comp.*;
import com.sun.tools.javac.resources.CompilerProperties.Errors;
import com.sun.tools.javac.tree.*;
import com.sun.tools.javac.tree.JCTree.*;
import com.sun.tools.javac.util.*;
import com.sun.tools.javac.util.JCDiagnostic.DiagnosticPosition;
import com.sun.tools.javac.util.List;


/**
 * Transforms modern switch constructs (Java 17+) into Java 8 compatible code.
 * <p><br>
 * This listener will rewrite entirely the switch for a better one.
 * <p>
 * Instead of placing the guard in the case body, it will be evaluated in the switch condition. <br>
 * Avoiding restarting the switch everytime a guard fail,
 * and storing an index to not reevaluate previous cases.
 * <p>
 * This method will convert cases labels into a ternary-chain that will placed in the switch condition. <br>
 * And case labels will be changed to match their position in the switch.
 * <p>
 * To evaluate the selector one, it is stored in a synthetic variable, in a block around the switch. <br>
 * The patterns are placed in a ternary-chain of {@code instanceof},
 * and the bindings used by the bodies are exported into variables declared the same way.
 */
public class SwitchRetrofittingTaskListener implements TaskListener {
  // region compiler compatibility

  /** {@link Operators} doesn't exist before Java 9, and its method is package-private. */
  private static Method RESOLVE_BINARY;
  /** Because we're compiling with Java 25, the old method (without guards) doesn't exist. */
  private static Method LEGACY_MAKE_CASE;
  /** {@code Types.isUnconditionallyExact()} is named {@code isUnconditionallyExactTypeBased()} after Java 25. */
  private static Method IS_EXACT;
  /** {@link Flags#BLOCK} changed on Java 28. */
  private static final int BLOCK = UnsafeUtils.<Integer>get(Flags.class, "BLOCK");
  /** Some internal states to avoid getting errors every time we try to use a missing feature. */
  private static boolean GUARD = true, CONSTANT_CASE = true;

  public static final boolean UNAVAILABLE =
    Arrays.stream(JCSwitch.class.getFields()).noneMatch(f -> f.getName().equals("patternSwitch"));

  public OperatorSymbol resolveBinary(DiagnosticPosition pos, Tag tag, Type left, Type right) {
    try {
      if (RESOLVE_BINARY == null) {
        RESOLVE_BINARY = Operators.class.getDeclaredMethod(
          "resolveBinary", DiagnosticPosition.class, Tag.class, Type.class, Type.class);
        RESOLVE_BINARY.setAccessible(true);
      }
      return (OperatorSymbol)RESOLVE_BINARY.invoke(ops, pos, tag, left, right);
    } catch (Exception e) {
      throw new IllegalStateException("[jabel] Failed to find the operator " + tag + " of " + left + ", " + right, e);
    }
  }

  /** Returns {@code null} is unsupported. */
  public JCExpression getGuard(JCCase caseTree) {
    if (GUARD) {
      try { return caseTree.getGuard(); }
      catch (LinkageError ignored) { GUARD = false; }
    }
    // Java 17-20 previews have the guard in the label
    for (JCTree label : caseTree.getLabels()) {
      switch (getClassName(label)) {
        case "JCPatternCaseLabel": // Java 19-20
          JCExpression guard = getFieldValue(label, "guard");
          if (guard != null) return guard;
          break;
        case "JCGuardPattern": // Java 17-18
          return getFieldValue(label, "expr");
      }
    }
    return null;
  }

  public void setGuard(JCCase caseTree, JCExpression guard) {
    if (!GUARD) return;
    try { caseTree.guard = guard; }
    catch (LinkageError ignored) { GUARD = false; }
    //TODO: set in label too?
  }

  @SuppressWarnings("unchecked")
  public JCCase makeCase(CaseTree.CaseKind kind, List<? extends JCTree> labels, List<JCStatement> stats, JCTree body) {
    if (GUARD) {
      try { return make.Case(kind, (List<JCCaseLabel>)labels, null, stats, body); }
      catch (LinkageError ignored) { GUARD = false; }
    }
    try {
      if (LEGACY_MAKE_CASE == null) LEGACY_MAKE_CASE =
        TreeMaker.class.getMethod("Case", CaseTree.CaseKind.class, List.class, List.class, JCTree.class);
      return (JCCase)LEGACY_MAKE_CASE.invoke(make, kind, labels, stats, body);
    } catch (Exception ignored) { // Hope this never happen...
      throw new IllegalStateException("[jabel] Failed to make case with labels: " + labels);
    }
  }

  public JCTree makeLabel(int i) {
    JCLiteral lit = make.Literal(i);
    if (CONSTANT_CASE) {
      try { return (JCTree)(Object)make.ConstantCaseLabel(lit); } // Java 19+
      catch (LinkageError ignored) { CONSTANT_CASE = false; }
    }
    return lit; // Java 17-18
  }

  public boolean isUnconditionallyExact(Type source, Type target) {
    try {
      if (IS_EXACT == null)
        IS_EXACT = Arrays.stream(Types.class.getMethods())
                         .filter(m -> m.getName().equals("isUnconditionallyExact") ||
                                      m.getName().equals("isUnconditionallyExactTypeBased"))
                         .findFirst()
                         .orElseThrow(NoSuchMethodException::new);
      return (boolean)IS_EXACT.invoke(types, source, target);
    } catch (Exception e) {
      throw new IllegalStateException("[jabel] Failed to check exactness of " + source + " to " + target, e);
    }
  }

  /** For values missing in Java 25. */
  @SuppressWarnings("unchecked")
  public <T> T getFieldValue(Object obj, String name) {
    try { return (T)obj.getClass().getField(name).get(obj); }
    catch (Exception ignored) { return null; }
  }

  public String getClassName(Object obj) {
    return obj == null ? "" : obj.getClass().getSimpleName();
  }

  /** Check if this tree node is a pattern (binding, record, case label, or any). */
  public boolean isPattern(JCTree label) {
    return getClassName(label).contains("Pattern");
  }

  public boolean isRecordPattern(JCTree label) {
    return getClassName(label).equals("JCRecordPattern");
  }

  public JCExpression getLabelExpression(JCTree label) {
    if (label instanceof JCExpression) return (JCExpression)label; // Java 17-18
    if (getClassName(label).equals("JCConstantCaseLabel")) return ((JCConstantCaseLabel)label).expr;
    return null;
  }

  /**
   * Get the pattern of a label, as Java 19+ wraps it in a pattern case label. <br>
   * Also unwraps the guarded pattern of Java 17-18 and the parenthesized patterns of Java 17-20.
   */
  public JCTree getPattern(JCTree label) {
    if (getClassName(label).equals("JCPatternCaseLabel")) label = (JCTree)(Object)((JCPatternCaseLabel)label).pat;
    if (getClassName(label).equals("JCGuardPattern")) label = getFieldValue(label, "patt");
    while (getClassName(label).equals("JCParenthesizedPattern")) label = getFieldValue(label, "pattern");
    return label;
  }

  // end region
  // region task listener

  protected final TreeMaker make;
  protected final Symtab syms;
  protected final Names names;
  protected final Types types;
  protected final Log log;
  protected final Operators ops;
  protected final Attr attr;
  protected final Resolve rs;
  protected final Enter enter;

  private int tempVarCounter;
  private Symbol currentOwner;

  public SwitchRetrofittingTaskListener(Context context) {
    make = TreeMaker.instance(context);
    syms = Symtab.instance(context);
    names = Names.instance(context);
    types = Types.instance(context);
    log = Log.instance(context);
    ops = UNAVAILABLE ? null : Operators.instance(context);
    attr = Attr.instance(context);
    rs = Resolve.instance(context);
    enter = Enter.instance(context);
  }

  @Override
  public void started(TaskEvent e) {}

  @Override
  public void finished(TaskEvent e) {
    if (UNAVAILABLE || e.getKind() != TaskEvent.Kind.ANALYZE || e.getTypeElement() == null) return;
    if (!(e.getCompilationUnit() instanceof JCCompilationUnit)) return;
    if (log.nerrors > 0) return; // Ignore when there are syntax errors

    JCCompilationUnit jcu = (JCCompilationUnit)e.getCompilationUnit();
    JavaFileObject prev = log.useSource(jcu.sourcefile);
    try {
      for (JCTree def : jcu.defs) {
        if (def instanceof JCClassDecl && ((JCClassDecl)def).sym == e.getTypeElement())
          new SwitchTranslator().translate(def);
      }
    } finally {
      log.useSource(prev);
    }
  }


  public class SwitchTranslator extends TreeTranslator {
    /** Tracks the owner for the synthetic variables. */
    @Override
    public <T extends JCTree> T translate(T tree) {
      Symbol prev = currentOwner;
      if (tree instanceof JCClassDecl ||
          tree instanceof JCMethodDecl ||
          currentOwner instanceof ClassSymbol && tree instanceof JCVariableDecl)
        currentOwner = TreeInfo.symbolFor(tree);
      // An initializer block is owned by a fake method
      else if (currentOwner instanceof ClassSymbol && tree instanceof JCBlock)
        currentOwner = new MethodSymbol(TreeInfo.flags(tree) | BLOCK, names.empty, null, currentOwner);

      try { return super.translate(tree); }
      finally { currentOwner = prev; }
    }

    @Override
    public void visitSwitch(JCSwitch tree) {
      super.visitSwitch(tree);
      if (!tree.patternSwitch) return;
      tree.patternSwitch = false; // TransPatterns must not re-process our output

      make.at(tree.pos);
      ListBuffer<JCStatement> defs = new ListBuffer<>();
      JCSwitch ns = transformSwitch(tree.selector, tree.cases, defs);
      tree.selector = ns.selector;
      tree.cases = ns.cases;

      // { <synthetic variables>; switch (...) {...} }
      if (defs.nonEmpty()) result = make.Block(0, defs.append(tree).toList());
    }

    @Override
    public void visitSwitchExpression(JCSwitchExpression tree) {
      super.visitSwitchExpression(tree);
      make.at(tree.pos);
      if (!tree.patternSwitch) {
        tree.cases = injectDefault(getLocalVar(tree.selector), tree.cases, false);
        return;
      }
      tree.patternSwitch = false; // TransPatterns must not re-process our output

      ListBuffer<JCStatement> defs = new ListBuffer<>();
      JCSwitch ns = transformSwitch(tree.selector, tree.cases, defs);
      tree.selector = ns.selector;
      tree.cases = ns.cases;

      // let <synthetic variables> in switch (...) {...}
      // Unlike a declaration before the statement, this works everywhere.
      if (defs.nonEmpty()) result = makeLetExpr(defs.toList(), (JCExpression)(Object)tree);
    }

    //TODO: remove that at Java 28 support?
    @Override
    public void visitTypeTest(JCInstanceOf tree) {
      super.visitTypeTest(tree);
      if (tree.expr.type != null) checkExactness(tree.pattern, tree.expr.type);
    }
  }

  /** Collects the bindings declared by the condition, and replaces them by the exported ones. */
  public class BindingsScanner extends TreeScanner {
    boolean body;
    Set<Symbol> declared = new HashSet<>();
    Map<Symbol, VarSymbol> exported = new LinkedHashMap<>();

    @Override
    public void visitBindingPattern(JCBindingPattern tree) {
      if (!body) declared.add(tree.var.sym);
      super.visitBindingPattern(tree);
    }

    @Override
    public void visitIdent(JCIdent tree) {
      if (!body || !declared.contains(tree.sym)) return;
      tree.sym = exported.computeIfAbsent(tree.sym, b -> {
        b.flags_field |= Flags.SYNTHETIC; // So debuggers only show the exported one
        return new VarSymbol(0, b.name, types.erasure(b.type), currentOwner);
      });
    }

    public Map<Symbol, VarSymbol> collect(JCExpression condition, List<JCStatement> statements) {
      scan(condition);
      if (declared.isEmpty()) return exported;
      body = true;
      scan(statements);
      return exported;
    }
  }


  /** Moved variables used by the new switch will be added to {@code defs}. */
  public JCSwitch transformSwitch(JCExpression selector, List<JCCase> cases, ListBuffer<JCStatement> defs) {
    boolean hasNull = hasLabel(cases, this::isNull);
    VarSymbol sel = captureSelector(selector, hasNull, defs);
    boolean classic = isClassicSwitch(sel, cases);
    // With guards, the compiler still maps the constants of a classic switch, but to their position
    Map<JCTree, Integer> positions = !classic && isClassicType(sel.type) ? new LinkedHashMap<>() : null;
    ArrayList<JCExpression> conditions = new ArrayList<>();

    // The condition of each label in their order, null if it always matches
    for (JCCase c : cases) {
      JCExpression guard = getGuard(c), test = null;
      boolean hasPattern = false, unconditional = false;

      for (JCTree label : c.getLabels()) {
        if (label instanceof JCDefaultCaseLabel) continue;
        if (!isPattern(label)) {
          if (positions != null) positions.put(label, isNull(label) ? -1 : conditions.size());
          if (!classic && !isNull(label))
            conditions.add(positions != null ? null : buildConstantCondition(label, sel));
          continue;
        }

        // Several patterns in a case cannot declare bindings, so they share the same position
        JCTree pattern = getPattern(label);
        checkExactness(pattern, sel.type);
        JCExpression match = matchPattern(pattern, sel, c, guard != null);
        hasPattern = true;
        if (match == null) unconditional = true;
        else test = test == null ? match : makeBinary(Tag.OR, test, match);
      }

      // The unconditional pattern of a classic switch acts as the default case
      if (!hasPattern || classic) continue;
      JCExpression cond = exportBindings(makeAnd(unconditional ? null : test, guard), c, defs);
      conditions.add(cond == null && positions != null ? make.Literal(true) : cond);
    }

    relabelCases(classic, cases);
    return make.Switch(
      classic ? make.Ident(sel) :
      positions != null ? buildClassicSwitchCondition(sel, hasNull, conditions, positions, defs) :
      buildSwitchCondition(sel, hasNull, conditions),
      injectDefault(sel, cases, !classic)
    );
  }

  /** Stores the selector in a synthetic variable if it cannot be evaluated several times. */
  public VarSymbol captureSelector(JCExpression sel, boolean hasNull, ListBuffer<JCStatement> defs) {
    boolean nullCheck = !hasNull && !sel.type.isPrimitive();
    VarSymbol sym = nullCheck ? null : getLocalVar(sel);
    if (sym != null) return sym;
    JCVariableDecl var = makeVar(
      sel.type.hasTag(TypeTag.BOT) ? syms.objectType : types.erasure(sel.type),
      Flags.FINAL,
      nullCheck ? attr.makeNullCheck(sel) : sel
    );
    defs.append(var);
    return var.sym;
  }

  /** Replaces the labels by the position of their condition. The compiler then expands them. */
  @SuppressWarnings("unchecked")
  public void relabelCases(boolean classic, List<JCCase> cases) {
    int i = 0;
    for (JCCase c : cases) {
      ListBuffer<JCTree> labels = new ListBuffer<>();
      boolean hasPattern = false;
      for (JCTree label : c.getLabels()) {
        if (label instanceof JCDefaultCaseLabel || classic && isPattern(label))
          labels.append(make.DefaultCaseLabel());
        else if (classic)
          labels.append(label); // The compiler maps the constants and null itself
        else if (isNull(label))
          labels.append(makeLabel(-1));
        else if (!hasPattern) {
          labels.append(makeLabel(i++)); // The patterns of a case share the same position
          hasPattern = isPattern(label);
        }
      }
      c.labels = (List<JCCaseLabel>)(Object)labels.toList();
      setGuard(c, null);
    }
  }

  public JCExpression buildSwitchCondition(VarSymbol sel, boolean hasNull, ArrayList<JCExpression> conditions) {
    JCExpression ternary = make.Literal(conditions.size());
    for (int i=conditions.size()-1; i>=0; i--) {
      JCExpression cond = conditions.get(i);
      ternary = cond == null ? make.Literal(i) : makeConditional(cond, make.Literal(i), ternary);
    }
    if (!hasNull) return ternary;
    return makeConditional(makeBinary(Tag.EQ, make.Ident(sel), makeNull()), make.Literal(-1), ternary);
  }

  /**
   * Builds the ternary-chain of a classic switch with guards, the position of the constant matching the selector.
   * So only the patterns before it are tested: {@code k < 1 ? k : c1 ? 1 : k}.
   */
  public JCExpression buildClassicSwitchCondition(VarSymbol sel, boolean hasNull, ArrayList<JCExpression> conditions,
                                                  Map<JCTree, Integer> positions, ListBuffer<JCStatement> defs) {
    JCVariableDecl var = makeVar(syms.intType, 0, make.Literal(conditions.size()));
    defs.append(var);

    // switch (sel) { case A: k = 0; break; ... }, with the constants
    JCSwitch positionSwitch = make.Switch(make.Ident(sel), List.nil());
    ListBuffer<JCCase> cases = new ListBuffer<>();
    positions.forEach((label, i) -> {
      JCBreak exit = make.Break(null);
      exit.target = positionSwitch;
      JCStatement assign = make.Assignment(var.sym, make.Literal(i));
      cases.append(makeCase(CaseTree.CaseKind.STATEMENT, List.of(label), List.of(assign, exit), null));
    });
    positionSwitch.cases = cases.toList();
    defs.append(positionSwitch);

    JCExpression ternary = make.Ident(var.sym);
    for (int i=conditions.size()-1; i>=0; i--) {
      JCExpression cond = conditions.get(i);
      if (cond == null) continue; // A constant
      ternary = makeConditional(cond, make.Literal(i), ternary);
      // After constants, and before the first pattern if the selector can be null
      if (i == 0 ? hasNull : conditions.get(i - 1) == null) ternary = makeConditional(
        makeBinary(Tag.LT, make.Ident(var.sym), make.Literal(i)),
        make.Ident(var.sym),
        ternary
      );
    }
    return ternary;
  }

  public JCExpression buildConstantCondition(JCTree label, VarSymbol sel) {
    JCExpression expr = getLabelExpression(label);
    Symbol sym = TreeInfo.symbol(expr);

    // sel instanceof Enum && sel == Enum.expr (check type first to avoid loading the class)
    if (sym != null && (sym.flags() & Flags.ENUM) != 0) return makeAnd(
      makeTypeTest(make.Ident(sel), make.Type(types.erasure(sym.type))),
      makeBinary(Tag.EQ, make.Ident(sel), make.QualIdent(sym))
    );
    // sel.equals(expr)
    if (!expr.type.isPrimitive())
      return makeCall(make.Ident(sel), names.equals, List.of(expr));
    //TODO: use Float#floatToIntBits() result as a selector?
    // Boxed.xxxToxxxBits(sel) == Boxed.xxxToxxxBits(expr)
    if (expr.type.hasTag(TypeTag.FLOAT) || expr.type.hasTag(TypeTag.DOUBLE)) {
      ClassSymbol boxed = types.boxedClass(expr.type);
      Name name = names.fromString(expr.type.hasTag(TypeTag.FLOAT) ? "floatToIntBits" : "doubleToLongBits");
      return makeBinary(
        Tag.EQ,
        makeCall(make.QualIdent(boxed), name, List.of(make.Ident(sel))),
        makeCall(make.QualIdent(boxed), name, List.of(expr))
      );
    }
    // sel == expr
    return makeBinary(Tag.EQ, make.Ident(sel), expr);
  }

  /**
   * A type pattern without guard is only tested, and its binding is declared by the body.
   * The others are left to the compiler, which will expand them.
   * @return the condition to match the pattern, or {@code null} if it always matches.
   */
  public JCExpression matchPattern(JCTree pattern, VarSymbol sel, JCCase c, boolean guarded) {
    JCVariableDecl var = getPatternVar(pattern);
    //TODO: Should we merge cases of the same record?
    //      The specification is not defining this case, but this avoids a little side effect.
    if (guarded || var == null) return makeTypeTest(make.Ident(sel), pattern);

    Type type = var.sym.type;
    boolean test = !isUnconditional(var, sel.type);
    if (test && (sel.type.isPrimitive() || type.isPrimitive())) return makeTypeTest(make.Ident(sel), pattern);
    if (!var.name.isEmpty() && c.stats.nonEmpty())
      c.stats = c.stats.prepend(make.VarDef(var.sym, make.Ident(sel)));
    return test ? makeTypeTest(make.Ident(sel), make.Type(types.erasure(type))) : null;
  }

  public JCExpression exportBindings(JCExpression cond, JCCase c, ListBuffer<JCStatement> defs) {
    for (Map.Entry<Symbol, VarSymbol> e : new BindingsScanner().collect(cond, c.stats).entrySet()) {
      VarSymbol var = e.getValue();
      defs.append(make.VarDef(
        var,
        !var.type.isPrimitive() ? makeNull() :
        var.type.hasTag(TypeTag.BOOLEAN) ? make.Literal(false) :
        make.TypeCast(var.type, make.Literal(0))
      ));
      cond = makeAnd(
        cond,
        makeLetExpr(List.of(make.Assignment(var, make.Ident(e.getKey()))), make.Literal(true))
      );
    }
    return cond;
  }

  /** Injects {@code default: throw new IncompatibleClassChangeError(...)} if no default exists. */
  public List<JCCase> injectDefault(VarSymbol sel, List<JCCase> cases, boolean useType) {
    if (hasLabel(cases, l -> l instanceof JCDefaultCaseLabel)) return cases;
    CaseTree.CaseKind kind = cases.isEmpty() ? CaseTree.CaseKind.STATEMENT : cases.head.getCaseKind();
    JCStatement stat = makeMatchExceptionThrow(sel, useType);
    return cases.prepend(makeCase(
      kind,
      List.of(make.DefaultCaseLabel()),
      List.of(stat),
      kind == CaseTree.CaseKind.RULE ? stat : null
    ));
  }


  /**
   * Primitive patterns (Java 23+ preview) needing an exactness check, like {@code i instanceof byte b},
   * uses {@code java.lang.runtime.ExactConversionsSupport}, which doesn't exist in Java 8. <br>
   * So they are reported, instead of letting the compiler crash.
   * And as this feature will be removed in Java 28, we only keeping a limited support.
   */
  public void checkExactness(JCTree pattern, Type target) {
    pattern = getPattern(pattern);
    if (isRecordPattern(pattern)) {
      JCRecordPattern record = (JCRecordPattern)pattern;
      Type site = types.capture(record.type != null ? record.type : record.deconstructor.type);
      List<? extends JCTree> nested = record.nested;
      for (Symbol s : record.record.getRecordComponents()) {
        if (nested.isEmpty()) break;
        checkExactness(nested.head, types.memberType(site, s));
        nested = nested.tail;
      }
      return;
    }

    JCVariableDecl var = getPatternVar(pattern);
    Type type = var != null ? var.sym.type : pattern.type;
    if (type == null) return;
    // Only with a primitive, or boxed, value, and a primitive in the test
    Type source = target.isPrimitive() ? target : types.unboxedType(target);
    if (!source.isPrimitive() || !target.isPrimitive() && !type.isPrimitive()) return;
    if (types.isSameType(source, type)) return;
    if (!isUnconditionallyExact(source, type))
      log.error(pattern, Errors.ProcMessager("[jabel] primitive pattern exactness is not supported: " + pattern));
  }

  // end region
  // region getters

  public boolean isNull(JCTree label) {
    JCExpression expr = getLabelExpression(label);
    return expr != null && TreeInfo.isNull(expr);
  }

  /** @return whether the type can be used for a switch: an enum, a String, an int or its boxed type. */
  public boolean isClassicType(Type type) {
    return (type.tsym.flags() & Flags.ENUM) != 0
        || types.isSameType(type, syms.stringType)
        || types.isAssignable(type, syms.intType);
  }

  /** @return whether the cases of a classic type are only constants, with a null and/or an unconditional pattern. */
  public boolean isClassicSwitch(VarSymbol sel, List<JCCase> cases) {
    return isClassicType(sel.type)
        && cases.stream().allMatch(c -> getGuard(c) == null)
        && !hasLabel(cases, l -> isPattern(l) && !isUnconditional(getPatternVar(l), sel.type));
  }

  /** @return whether the binding pattern matches every value of {@code type}, except null. */
  public boolean isUnconditional(JCVariableDecl var, Type type) {
    if (var == null) return false;
    Type varType = var.sym.type;
    if (type.isPrimitive() || varType.isPrimitive()) return types.isSameType(type, varType);
    return types.isSubtype(types.erasure(type), types.erasure(varType));
  }

  /** @return the local variable of {@code e}, which gives the same value without side effects, or {@code null}. */
  public VarSymbol getLocalVar(JCExpression e) {
    Symbol sym = TreeInfo.symbol(TreeInfo.skipParens(e));
    // Not a field, as it can be modified by another thread
    return sym instanceof VarSymbol && sym.owner != null && sym.owner.kind == Kinds.Kind.MTH ? (VarSymbol)sym : null;
  }

  /** Get the binding variable from a binding pattern. */
  public JCVariableDecl getPatternVar(JCTree pattern) {
    pattern = getPattern(pattern);
    return pattern instanceof JCBindingPattern ? ((JCBindingPattern)pattern).var : null;
  }

  public boolean hasLabel(List<JCCase> cases, Predicate<JCTree> condition) {
    return cases.stream().flatMap(c -> c.getLabels().stream()).anyMatch(condition);
  }

  // end region
  // region making

  public JCMethodInvocation makeCall(JCExpression receiver, Name name, List<JCExpression> args) {
    Env<AttrContext> env = enter.getEnv(currentOwner.enclClass());
    JCFieldAccess fa = make.Select(receiver, name);
    fa.sym = rs.resolveInternalMethod(receiver, env, receiver.type, name, TreeInfo.types(args), List.nil());
    fa.type = fa.sym.erasure(types);
    return make.App(fa, args);
  }

  public JCExpression makeNewClass(Type type, List<JCExpression> args) {
    Env<AttrContext> env = enter.getEnv(currentOwner.enclClass());
    return make.Create(rs.resolveInternalConstructor(null, env, type, TreeInfo.types(args), List.nil()), args);
  }

  public JCExpression makeTypeTest(JCExpression expr, JCTree pattern) {
    return make.TypeTest(expr, pattern).setType(syms.booleanType);
  }

  /** Only with int types. */
  public JCExpression makeConditional(JCExpression cond, JCExpression thenpart, JCExpression elsepart) {
    return make.Conditional(cond, thenpart, elsepart).setType(syms.intType);
  }

  public JCBinary makeBinary(JCTree.Tag optag, JCExpression lhs, JCExpression rhs) {
    JCBinary tree = make.Binary(optag, lhs, rhs);
    tree.operator = resolveBinary(tree, optag, lhs.type, rhs.type);
    tree.type = types.erasure(tree.operator.type.getReturnType());
    return tree;
  }

  public JCVariableDecl makeVar(Type type, long flags, JCExpression init) {
    return make.VarDef(
      new VarSymbol(
        Flags.SYNTHETIC | flags,
        names.fromString("$temp$" + tempVarCounter++),
        type,
        currentOwner
      ),
      init
    );
  }

  /** {@code lhs && rhs}, ignoring {@code null} operands. */
  public JCExpression makeAnd(JCExpression lhs, JCExpression rhs) {
    if (lhs == null) return rhs;
    if (rhs == null) return lhs;
    return makeBinary(Tag.AND, lhs, rhs);
  }

  public LetExpr makeLetExpr(List<JCStatement> defs, JCExpression expr) {
    LetExpr tree = make.LetExpr(defs, expr);
    // Without the constant value, else the compiler would only keep the value
    tree.type = expr.type.baseType();
    tree.needsCond = true; // Else the variables assigned by a condition are lost
    return tree;
  }

  public JCLiteral makeNull() {
    return make.Literal(TypeTag.BOT, null).setType(syms.botType);
  }

  public JCStatement makeMatchExceptionThrow(VarSymbol sel, boolean useType) {
    try {
      // Use MatchException from the classpath if available
      if (((ClassSymbol)syms.matchExceptionType.tsym).classfile != null)
        return make.Throw(makeNewClass(syms.matchExceptionType, List.of(makeNull(), makeNull())));
    } catch (LinkageError ignored) {} // Before Java 19

    JCExpression message = make.Literal("MatchException: Unhandled case");
    if (sel != null) {
      JCExpression value = make.Ident(sel);
      if (useType && !sel.type.isPrimitive())
        value = makeCall(makeCall(value, names.getClass, List.nil()), names.fromString("getName"), List.nil());
      message = makeBinary(Tag.PLUS, make.Literal("MatchException: Unhandled case: "), value);
    }
    return make.Throw(makeNewClass(syms.incompatibleClassChangeErrorType, List.of(message)));
  }

  // end region
}
