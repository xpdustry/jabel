package com.xpdustry.jabel;

import java.util.Arrays;
import java.util.List;

import com.sun.source.util.JavacTask;
import com.sun.source.util.Plugin;
import com.sun.tools.javac.api.BasicJavacTask;
import com.sun.tools.javac.util.Context;


public class JabelCompilerPlugin implements Plugin {
  static { ModulesRetrofittingTaskListener.openCompilerModule(); }

  @Override
  public void init(JavacTask task, String... args) {
    Context context = ((BasicJavacTask)task).getContext();
    List<String> options = Arrays.asList(args);
    
    new RecordAttributesFixer(context, options.contains("renameAttributes"));
    if (options.contains("onlyAttributes")) return;
    task.addTaskListener(new FeaturesRetrofittingTaskListener(context));
    task.addTaskListener(new RecordsRetrofittingTaskListener(context));
    task.addTaskListener(new MatchExceptionRetrofittingTaskListener(context));
    task.addTaskListener(new SwitchRetrofittingTaskListener(context));
    task.addTaskListener(new FlexibleMainRetrofittingTaskListener(context));
    task.addTaskListener(new ModulesRetrofittingTaskListener(context));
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
}
