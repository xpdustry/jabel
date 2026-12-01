package com.xpdustry.jabel;

import java.util.HashSet;
import java.util.Set;

import com.sun.source.util.TaskEvent;
import com.sun.source.util.TaskListener;
import com.sun.tools.javac.code.*;
import com.sun.tools.javac.code.Symbol.*;
import com.sun.tools.javac.comp.*;
import com.sun.tools.javac.tree.*;
import com.sun.tools.javac.tree.JCTree.*;
import com.sun.tools.javac.util.*;


/** Will generate the {@code toString()}, {@code hashCode()} and {@code equals()} methods. */
public class RecordsRetrofittingTaskListener implements TaskListener {
  protected final TreeMaker make;
  protected final Symtab syms;
  protected final Types types;
  protected final Names names;
  protected final Log log;
  protected final Attr attr;
  protected final Enter enter;
  protected final Set<ClassSymbol> records = new HashSet<>();

  public RecordsRetrofittingTaskListener(Context context) {
    make = TreeMaker.instance(context);
    syms = Symtab.instance(context);
    types = Types.instance(context);
    names = Names.instance(context);
    log = Log.instance(context);
    attr = Attr.instance(context);
    enter = Enter.instance(context);
  }

  @Override
  public void started(TaskEvent e) {
    if (e.getKind() == TaskEvent.Kind.ENTER && e.getCompilationUnit() instanceof JCCompilationUnit) {
      new RecordsScanner().scan((JCCompilationUnit)e.getCompilationUnit());
      return;
    }
    if (e.getKind() != TaskEvent.Kind.GENERATE || !(e.getTypeElement() instanceof ClassSymbol)) return;

    // Remove the flag to not write it in the files, as ASM cannot read it.
    ClassSymbol sym = (ClassSymbol)e.getTypeElement();
    if ((sym.flags_field & Flags.RECORD) == 0) return;
    sym.flags_field &= ~Flags.RECORD;
    records.add(sym);
  }

  @Override
  public void finished(TaskEvent e) {
    if (e.getKind() == TaskEvent.Kind.ANALYZE && e.getCompilationUnit() instanceof JCCompilationUnit) {
      if (log.nerrors > 0) return; // Ignore on error
      for (JCTree def : ((JCCompilationUnit)e.getCompilationUnit()).defs) {
        if (def instanceof JCClassDecl && ((JCClassDecl)def).sym == e.getTypeElement())
          new RecordsScanner().scan(def);
      }
      return;
    }

    if (e.getKind() != TaskEvent.Kind.GENERATE || !records.remove(e.getTypeElement())) return;
    // Rewrite flag to not break record patterns
    ((ClassSymbol)e.getTypeElement()).flags_field |= Flags.RECORD;
  }


  public class RecordsScanner extends TreeScanner {
    @Override
    public void visitClassDef(JCClassDecl tree) {
      super.visitClassDef(tree);
      if ((tree.mods.flags & Flags.RECORD) == 0) return;
      if (tree.sym != null) transformRecord(tree);
      // Prevent an implicit "extends java.lang.Record"
      else tree.extending = make.at(tree.pos).Type(syms.objectType);
    }
  }


  public void transformRecord(JCClassDecl tree) {
    make.at(tree.pos);
    List<JCVariableDecl> fields = TreeInfo.recordFields(tree);

    // "Type[a=" + this.a + ", b=" + this.b + "]"
    MethodSymbol method = getMethod(tree, names.toString);
    if (method != null) {
      JCExpression value = make.Literal(tree.name + "[");
      String separator = "";
      for (JCVariableDecl f : fields) {
        value = make.Binary(
          Tag.PLUS,
          make.Binary(Tag.PLUS, value, make.Literal(separator + f.name + "=")),
          makeThis(f)
        );
        separator = ", ";
      }
      value = make.Binary(Tag.PLUS, value, make.Literal("]"));
      addMethod(tree, method, value);
    }

    // (0 * 31 + Boxed.hashCode(this.a)) * 31 + Objects.hashCode(this.b)
    method = getMethod(tree, names.hashCode);
    if (method != null) {
      JCExpression value = make.Literal(0);
      for (JCVariableDecl f : fields) {
        Type type = f.sym.type;
        value = make.Binary(
          Tag.PLUS,
          make.Binary(Tag.MUL, value, make.Literal(31)),
          makeCall(
            make.QualIdent(type.isPrimitive() ? types.boxedClass(type) : syms.objectsType.tsym),
            names.hashCode,
            List.of(makeThis(f))
          )
        );
      }
      addMethod(tree, method, value);
    }

    // this == o || o instanceof Type && Objects.equals(this.b, ((Type)o).b) && this.a == ((Type)o).a
    method = getMethod(tree, names.equals);
    if (method != null) {
      Name o = method.params.head.name;
      JCExpression value = make.TypeTest(make.Ident(o), make.QualIdent(tree.sym));
      for (JCVariableDecl f : fields.reverse()) {
        Type type = f.sym.type;
        JCExpression same, other = make.Select(
          make.Parens(make.TypeCast(make.QualIdent(tree.sym), make.Ident(o))),
          f.name
        );

        if (type.hasTag(TypeTag.FLOAT) || type.hasTag(TypeTag.DOUBLE)) {
          ClassSymbol boxed = types.boxedClass(type);
          Name name = names.fromString(type.hasTag(TypeTag.FLOAT) ? "floatToIntBits" : "doubleToLongBits");
          same = make.Binary(
            Tag.EQ,
            makeCall(make.QualIdent(boxed), name, List.of(makeThis(f))),
            makeCall(make.QualIdent(boxed), name, List.of(other))
          );
        }
        else if (type.isPrimitive()) same = make.Binary(Tag.EQ, makeThis(f), other);
        else same = makeCall(make.QualIdent(syms.objectsType.tsym), names.equals, List.of(makeThis(f), other));
        value = make.Binary(Tag.AND, value, same);
      }
      value = make.Binary(Tag.OR, make.Binary(Tag.EQ, make.Ident(names._this), make.Ident(o)), value);
      addMethod(tree, method, value);
    }
  }

  public MethodSymbol getMethod(JCClassDecl tree, Name name) {
    for (Symbol s : tree.sym.members().getSymbolsByName(name)) {
      if (s instanceof MethodSymbol && (s.flags() & Flags.RECORD) != 0) return (MethodSymbol)s;
    }
    return null;
  }

  public void addMethod(JCClassDecl tree, MethodSymbol method, JCExpression value) {
    method.flags_field &= ~Flags.RECORD;
    JCMethodDecl def = make.MethodDef(method, make.Block(0, List.of(make.Return(value))));
    tree.defs = tree.defs.append(def);
    attr.attribStat(def, enter.getEnv(tree.sym));
  }

  public JCExpression makeThis(JCVariableDecl field) {
    return make.Select(make.Ident(names._this), field.name);
  }

  public JCExpression makeCall(JCExpression site, Name name, List<JCExpression> args) {
    return make.Apply(List.nil(), make.Select(site, name), args);
  }
}
