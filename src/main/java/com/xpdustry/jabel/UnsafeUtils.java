package com.xpdustry.jabel;

import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;


@SuppressWarnings({"deprecation", "removal", "unchecked"})
public class UnsafeUtils {
  private static final Unsafe unsafe;
  static {
    try {
      Field field = Unsafe.class.getDeclaredField("theUnsafe");
      field.setAccessible(true);
      unsafe = (Unsafe)field.get(null);
    } catch (Exception e) {
      throw new Error(e); // Make it important
    }
  }

  public static Unsafe the() {
    return unsafe;
  }

  public static <T> T get(Class<?> clazz, String name) {
    return get(find(clazz, name));
  }

  public static <T> T get(Field field) {
    return get(base(field), field);
  }

  public static <T> T get(Object obj, String name) {
    return get(obj, obj.getClass(), name);
  }

  public static <T> T get(Object obj, Class<?> type, String name) {
    return get(obj, (find(type, name)));
  }

  public static <T> T get(Object obj, Field field) {
    return get(obj, offset(field), field.getType());
  }

  public static <T> T get(Object obj, long offset, Class<?> type) {
    if (type == boolean.class) return (T)(Boolean)unsafe.getBoolean(obj, offset);
    if (type == byte.class) return (T)(Byte)unsafe.getByte(obj, offset);
    if (type == short.class) return (T)(Short)unsafe.getShort(obj, offset);
    if (type == char.class) return (T)(Character)unsafe.getChar(obj, offset);
    if (type == int.class) return (T)(Integer)unsafe.getInt(obj, offset);
    if (type == long.class) return (T)(Long)unsafe.getLong(obj, offset);
    if (type == float.class) return (T)(Float)unsafe.getFloat(obj, offset);
    if (type == double.class) return (T)(Double)unsafe.getDouble(obj, offset);
    return get(obj, offset);
  }

  public static <T> T get(Object obj, long offset) {
    return (T)unsafe.getObject(obj, offset);
  }

  public static void set(Class<?> clazz, String name, Object value) {
    set(find(clazz, name), value);
  }

  public static void set(Field field, Object value) {
    set(base(field), field, value);
  }

  public static void set(Object obj, String name, Object value) {
    set(obj, obj.getClass(), name, value);
  }

  public static void set(Object obj, Class<?> type, String name, Object value) {
    set(obj, find(type, name), value);
  }

  public static void set(Object obj, Field field, Object value) {
    set(obj, offset(field), value, field.getType());
  }

  public static void set(Object obj, long offset, Object value, Class<?> type) {
    if (type == boolean.class) unsafe.putBoolean(obj, offset, (boolean)value);
    else if (type == byte.class) unsafe.putByte(obj, offset, (byte)value);
    else if (type == short.class) unsafe.putShort(obj, offset, (short)value);
    else if (type == char.class) unsafe.putChar(obj, offset, (char)value);
    else if (type == int.class) unsafe.putInt(obj, offset, (int)value);
    else if (type == long.class) unsafe.putLong(obj, offset, (long)value);
    else if (type == float.class) unsafe.putFloat(obj, offset, (float)value);
    else if (type == double.class) unsafe.putDouble(obj, offset, (double)value);
    else set(obj, offset, value);
  }

  public static void set(Object obj, long offset, Object value) {
    unsafe.putObject(obj, offset, value);
  }

  public static long offset(Field field) {
    return Modifier.isStatic(field.getModifiers())
         ? unsafe.staticFieldOffset(field)
         : unsafe.objectFieldOffset(field);
  }

  public static Object base(Field field) {
    return unsafe.staticFieldBase(field);
  }

  /** Does recursive search. */
  public static Field find(Class<?> type, String name) {
    for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
      try { return c.getDeclaredField(name); }
      catch (NoSuchFieldException ignored) {}
    }
    throw new IllegalArgumentException("No field " + type.getName() + "#" + name + " found");
  }
}
