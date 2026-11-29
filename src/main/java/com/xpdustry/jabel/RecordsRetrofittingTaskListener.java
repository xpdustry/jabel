package com.xpdustry.jabel;

import java.util.HashSet;
import java.util.Set;

import com.sun.source.util.TaskEvent;
import com.sun.source.util.TaskListener;
import com.sun.tools.javac.code.*;
import com.sun.tools.javac.code.Symbol.ClassSymbol;
import com.sun.tools.javac.tree.*;
import com.sun.tools.javac.tree.JCTree.*;
import com.sun.tools.javac.util.*;


/** Will generate the {@code toString()}, {@code hashCode()} and {@code equals()} methods. */
public class RecordsRetrofittingTaskListener implements TaskListener {
  protected final TreeMaker make;
  protected final Symtab syms;
  protected final Types types;
  protected final Names names;
  protected final Set<ClassSymbol> records = new HashSet<>();

  public RecordsRetrofittingTaskListener(Context context) {
    make = TreeMaker.instance(context);
    syms = Symtab.instance(context);
    types = Types.instance(context);
    names = Names.instance(context);
  }

  @Override
  public void started(TaskEvent e) {
    if (e.getKind() == TaskEvent.Kind.ENTER && e.getCompilationUnit() instanceof JCCompilationUnit) {
      new TreeScanner() {
        @Override
        public void visitClassDef(JCClassDecl tree) {
          if ((tree.mods.flags & Flags.RECORD) != 0) transformRecord(tree);
          super.visitClassDef(tree);
        }
      }.scan((JCCompilationUnit)e.getCompilationUnit());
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
    if (e.getKind() != TaskEvent.Kind.GENERATE || !records.remove(e.getTypeElement())) return;
    // Rewrite flag to not break record patterns
    ((ClassSymbol)e.getTypeElement()).flags_field |= Flags.RECORD;
  }

  public void transformRecord(JCClassDecl tree) {
    make.at(tree.pos);
    // Prevent the implicit "extends java.lang.Record", which doesn't exist in Java 8
    if (tree.extending == null) tree.extending = make.Type(syms.objectType);
    List<JCVariableDecl> fields = TreeInfo.recordFields(tree);

    // "Type[a=" + this.a + ", b=" + this.b + "]"
    if (!hasMethod(tree, names.toString, List.nil())) {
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
      addMethod(tree, names.toString, syms.stringType, value, List.nil());
    }

    // 0 + Boxed.hashCode(this.a) * 31 + Objects.hashCode(this.b) * 31
    if (!hasMethod(tree, names.hashCode, List.nil())) {
      JCExpression value = make.Literal(0);
      for (JCVariableDecl f : fields) {
        Type type = getPrimitiveType(f);
        value = make.Binary(
          Tag.PLUS,
          make.Binary(Tag.MUL, value, make.Literal(31)),
          makeCall(
            make.QualIdent(type != null ? types.boxedClass(type) : syms.objectsType.tsym),
            names.hashCode,
            makeThis(f)
          )
        );
      }
      addMethod(tree, names.hashCode, syms.intType, value, List.nil());
    }

    // this == o || o instanceof Type && Objects.equals(this.b, ((Type)o).b) && Boxed.compare(this.a, ((Type)o).a) == 0
    if (!hasMethod(tree, names.equals, List.of(syms.objectType))) {
      Name o = names.fromString("o"), compare = names.fromString("compare");
      JCExpression value = make.TypeTest(make.Ident(o), make.Ident(tree.name));
      for (JCVariableDecl f : fields.reverse()) {
        Type type = getPrimitiveType(f);
        value = make.Binary(
          Tag.AND,
          value,
          make.Binary(
            Tag.EQ,
            makeCall(
              make.QualIdent(type != null ? types.boxedClass(type) : syms.objectsType.tsym),
              type != null ? compare : names.equals,
              makeThis(f),
              make.Select(
                make.Parens(make.TypeCast(make.Ident(tree.name), make.Ident(o))),
                f.name
              )
            ),
            make.Literal(type != null ? 0 : true)
          )
        );
      }
      addMethod(
        tree,
        names.equals,
        syms.booleanType,
        make.Binary(Tag.OR, make.Binary(Tag.EQ, make.Ident(names._this), make.Ident(o)), value),
        List.of(make.VarDef(make.Modifiers(Flags.PARAMETER), o, make.Type(syms.objectType), null))
      );
    }
  }

  public boolean hasMethod(JCClassDecl tree, Name name, List<Type> args) {
    for (JCTree def : tree.defs) {
      if (!(def instanceof JCMethodDecl) || ((JCMethodDecl)def).name != name) continue;
      List<JCVariableDecl> params = ((JCMethodDecl)def).params;
      List<Type> types = args;
      for (; params.nonEmpty() && types.nonEmpty(); params = params.tail, types = types.tail) {
        //FIXME: this does not check for the actual type,
        //       and will make a fatal error at compilation if another class override the name
        if (TreeInfo.name(TreeInfo.typeIn(params.head.vartype)) != types.head.tsym.name) break;
      }
      if (params.isEmpty() && types.isEmpty()) return true;
    }
    return false;
  }

  public Type getPrimitiveType(JCVariableDecl field) {
    if (!(field.vartype instanceof JCPrimitiveTypeTree)) return null;
    return syms.typeOfTag[((JCPrimitiveTypeTree)field.vartype).typetag.ordinal()];
  }

  public JCExpression makeThis(JCVariableDecl field) {
    return make.Select(make.Ident(names._this), field.name);
  }

  public JCExpression makeCall(JCExpression site, Name name, JCExpression... args) {
    return make.Apply(List.nil(), make.Select(site, name), List.from(args));
  }

  public void addMethod(JCClassDecl tree, Name name, Type type, JCExpression value, List<JCVariableDecl> args) {
    tree.defs = tree.defs.append(make.MethodDef(
      make.Modifiers(Flags.PUBLIC | Flags.FINAL),
      name,
      make.Type(type),
      List.nil(),
      args,
      List.nil(),
      make.Block(0, List.of(make.Return(value))),
      null
    ));
  }
}
