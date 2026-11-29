package com.xpdustry.jabel;

import com.sun.source.util.TaskEvent;
import com.sun.source.util.TaskListener;
import com.sun.tools.javac.code.*;
import com.sun.tools.javac.code.Symbol.*;
import com.sun.tools.javac.code.Type.ClassType;
import com.sun.tools.javac.code.Type.MethodType;
import com.sun.tools.javac.util.*;


/** Creates a {@link MatchException} stub referencing a {@link RuntimeException}, which is not usable by user code. */
public class MatchExceptionRetrofittingTaskListener implements TaskListener {
  protected final Symtab syms;
  protected final Names names;
  protected boolean done;

  public MatchExceptionRetrofittingTaskListener(Context context) {
    syms = Symtab.instance(context);
    names = Names.instance(context);
  }

  @Override
  public void started(TaskEvent e) {}

  @Override
  public void finished(TaskEvent e) {
    if (done || e.getKind() != TaskEvent.Kind.ENTER) return;
    done = true;
    ClassSymbol c;
    try {
      // Don't patch if it's in the classpath. Meaning we are not targeting lower than Java 21
      c = (ClassSymbol)syms.matchExceptionType.tsym;
      if (c.classfile != null) return;
    } catch (LinkageError ignored) { return; } // Patch not available in this JDK

    syms.removeClass(c.packge().modle, c.flatname); // Hide it from user code
    c.flatname = c.fullname = syms.runtimeExceptionType.tsym.flatName();
    c.flags_field = Flags.PUBLIC;
    c.type = syms.matchExceptionType;
    ((ClassType)c.type).supertype_field = syms.runtimeExceptionType;
    c.members_field = Scope.WriteableScope.create(c);
    c.members_field.enter(new MethodSymbol(
      Flags.PUBLIC,
      names.init,
      new MethodType(List.of(syms.stringType, syms.throwableType), syms.voidType, List.nil(), syms.methodClass),
      c
    ));
    c.completer = Completer.NULL_COMPLETER;
  }
}
