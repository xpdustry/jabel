package com.xpdustry.jabel;

import java.lang.reflect.Method;
import java.util.*;

import com.sun.tools.javac.code.*;
import com.sun.tools.javac.code.Symbol.*;
import com.sun.tools.javac.jvm.*;
import com.sun.tools.javac.util.*;


//TODO: crappy
/**
 * Keep attributes of records and sealed classes for incremental compilation.
 * <p>
 * As D8 doesn't expect the record attribute in a Java 8 class, it can get another name. <br>
 * But tools rewriting the classes, like gradle's shadow, keep this unknown attribute but break its indexes,
 * so these attribute readers of {@link ClassReader} repair it.
 */
public class RecordAttributesFixer extends HashMap<Name, Object> {
  private static final long serialVersionUID = 8408939599285603342L;

  protected final ClassReader reader;
  protected final Names names;
  protected final Name record;

  public RecordAttributesFixer(Context context, boolean rename) {
    super(UnsafeUtils.<Map<Name, Object>>get(ClassReader.instance(context), "attributeReaders"));
    reader = ClassReader.instance(context);
    names = Names.instance(context);
    record = names.fromString("jabel.Record");
    int target = Target.instance(context).majorVersion;

    // Override attributes version
    Object attr = super.get(names.fromString("Record"));
    if (attr != null) {
      UnsafeUtils.set(attr, "version", ClassFile.Version.V52);
      put(record, attr);
      if (rename && target < 60) UnsafeUtils.set(names, "Record", record);
    }
    attr = super.get(names.fromString("PermittedSubclasses"));
    if (attr != null) UnsafeUtils.set(attr, "version", ClassFile.Version.V52);

    UnsafeUtils.set(reader, "attributeReaders", this);

    // Force compiler to write permitted subclasses bellow Java 15
    if (target >= 59) return;
    try {
      ClassWriter writer = ClassWriter.instance(context);
      Method method = ClassWriter.class.getDeclaredMethod("writePermittedSubclassesIfNeeded", ClassSymbol.class);
      method.setAccessible(true);
      writer.addExtraAttributes(s -> {
        try { return s instanceof ClassSymbol ? (int)method.invoke(writer, s) : 0; }
        catch (Exception e) { throw new RuntimeException(e); }
      });
    } catch (Throwable ignored) {} // Below Java 16
  }

  @Override
  public Object get(Object key) {
    Object attrReader = super.get(key);
    if (key != record || attrReader == null) return attrReader;

    try {
      ByteBuffer buf = UnsafeUtils.get(reader, "buf");
      int[] pool = readPool(buf);
      if (!seemsRewritten(buf, pool) || repairRecord(buf, pool)) return attrReader;
    } catch (Exception ignored) {}
    return null;
  }

  /** javac writes the entry of a class before the one of its name, unlike ASM which rebuilds the whole pool. */
  public boolean seemsRewritten(ByteBuffer buf, int[] pool) throws Exception {
    int self = buf.getChar(pool[pool.length - 1] + 2); // After the access flags
    return buf.getChar(pool[self] + 1) < self;
  }

  public boolean repairRecord(ByteBuffer buf, int[] pool) throws Exception {
    int p = pool[pool.length - 1] + 6; // After the access flags, the class and its super class
    p += 2 + 2 * buf.getChar(p); // Interfaces
    ArrayList<int[]> fields = new ArrayList<>(); // Name, descriptor, "Signature" and signature
    int count = buf.getChar(p);
    p += 2;
    for (int i = 0; i < count; i++) {
      int[] field = {buf.getChar(p + 2), buf.getChar(p + 4), 0, 0};
      boolean instance = (buf.getChar(p) & Flags.STATIC) == 0;
      p += 8;
      for (int a = 0, attrs = buf.getChar(p - 2); a < attrs; a++) {
        if (isUtf8(buf, pool, buf.getChar(p), names.Signature)) {
          field[2] = buf.getChar(p);
          field[3] = buf.getChar(p + 6);
        }
        p += 6 + buf.getInt(p + 2);
      }
      if (instance) fields.add(field);
    }

    int q = UnsafeUtils.<Integer>get(reader, "bp");
    if (buf.getChar(q) != fields.size()) return false;
    q += 2;
    for (int[] field : fields) {
      put(buf, q, field[0]);
      put(buf, q + 2, field[1]);
      q += 6;
      for (int a = 0, attrs = buf.getChar(q - 2); a < attrs; a++) {
        int length = buf.getInt(q + 2);
        if (length == 2 && field[2] != 0) { // The signature
          put(buf, q, field[2]);
          put(buf, q + 6, field[3]);
        } else put(buf, q, field[0]); // An attribute named like the field, so ignored, like the annotations
        q += 6 + length;
      }
    }
    return true;
  }

  public static int[] readPool(ByteBuffer buf) throws Exception {
    int count = buf.getChar(8), p = 10;
    int[] offsets = new int[count + 1];
    for (int i = 1; i < count; i++) {
      offsets[i] = p;
      switch (buf.elems[p]) {
        case ClassFile.CONSTANT_Utf8:
          p += 3 + buf.getChar(p + 1);
          break;
        case ClassFile.CONSTANT_Long:
        case ClassFile.CONSTANT_Double:
          p += 9;
          i++;
          break;
        case ClassFile.CONSTANT_Class:
        case ClassFile.CONSTANT_String:
        case ClassFile.CONSTANT_MethodType:
        case ClassFile.CONSTANT_Module:
        case ClassFile.CONSTANT_Package:
          p += 3;
          break;
        case ClassFile.CONSTANT_MethodHandle:
          p += 4;
          break;
        default: p += 5; // The other entries take 4 bytes
      }
    }
    offsets[count] = p;
    return offsets;
  }

  public static boolean isUtf8(ByteBuffer buf, int[] pool, int index, Name value) throws Exception {
    return index > 0 && index < pool.length - 1 && buf.elems[pool[index]] == ClassFile.CONSTANT_Utf8
        && value.contentEquals(new String(buf.elems, pool[index] + 3, buf.getChar(pool[index] + 1), "UTF-8"));
  }

  public static void put(ByteBuffer buf, int p, int value) {
    buf.elems[p] = (byte)(value >> 8);
    buf.elems[p + 1] = (byte)value;
  }
}
