// Examples made by Claude Opus 4.5

import java.util.ArrayList;
import java.util.HashMap;


/**
 * Examples of Java 10 features desugared by the compiler: <br>
 *
 * <strong>LOCAL_VARIABLE_TYPE_INFERENCE (var)</strong>
 * <pre>
 * // Source (Java 10+):
 * var str = "hello";
 * var list = new ArrayList&lt;String&gt;();
 * for (var i = 0; i &lt; 10; i++) { }
 * for (var item : list) { }
 *
 * // Decompiled (Java 8):
 * String str = "hello";
 * ArrayList&lt;String&gt; list = new ArrayList&lt;String&gt;();
 * for (int i = 0; i &lt; 10; i++) { }
 * for (String item : list) { }
 * </pre>
 */
public class Java10FeaturesExample {
  String inferredTypes() {
    var list = new ArrayList<String>();
    var map = new HashMap<String, Integer>();
    for (var i = 0; i < 3; i++) list.add("item" + i);
    for (var item : list) map.put(item, item.length());
    var total = 0;
    for (var length : map.values()) total += length;
    return list + " " + total;
  }
}
