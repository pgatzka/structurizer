package io.github.pgatzka.structurizer.internal;

import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Everything that was observed at one position of the JSON structure, merged over all samples.
 * Memory use depends on the size of the structure, not on the size of the input.
 */
final class Shape {

  static final int BOOLEAN = 1;
  static final int STRING = 2;
  static final int NUMBER = 4;
  static final int ARRAY = 8;
  static final int OBJECT = 16;

  static final class Field {
    final Shape shape;

    /** Number of objects in which the key was present. */
    long present;

    Field(Shape shape) {
      this.shape = shape;
    }
  }

  @Nullable Shape parent;
  final String segment;

  long nulls;
  long booleans;
  long strings;
  long integrals;
  long floats;
  long arrays;
  long objects;

  long minInt = Long.MAX_VALUE;
  long maxInt = Long.MIN_VALUE;

  /** An integral number did not fit into 64 bits. */
  boolean bigInt;

  /** Merged shape of all array elements. */
  @Nullable Shape element;

  /** Keys of the object while it is treated as a record. Null once it is a map. */
  @Nullable LinkedHashMap<String, Field> fields;

  /** Merged shape of all values once the object is treated as a map. */
  @Nullable Shape mapValue;

  @Nullable String mapReason;
  boolean forcedRecord;

  Shape(@Nullable Shape parent, String segment) {
    this.parent = parent;
    this.segment = segment;
  }

  static String fieldSegment(String key) {
    return key.matches("[A-Za-z_][A-Za-z0-9_]*") ? "." + key : "['" + key + "']";
  }

  /** Bit mask of the non-null kinds of value seen here. */
  int kinds() {
    int k = 0;
    if (booleans > 0) k |= BOOLEAN;
    if (strings > 0) k |= STRING;
    if (integrals > 0 || floats > 0) k |= NUMBER;
    if (arrays > 0) k |= ARRAY;
    if (objects > 0) k |= OBJECT;
    return k;
  }

  String path() {
    StringBuilder sb = new StringBuilder();
    appendPath(sb);
    return sb.toString();
  }

  private void appendPath(StringBuilder sb) {
    if (parent != null) {
      parent.appendPath(sb);
    }
    sb.append(segment);
  }

  Shape element() {
    if (element == null) {
      element = new Shape(this, "[*]");
    }
    return element;
  }

  /** Turns the object into a map by merging the shapes of all its values into one. */
  Shape collapse(@Nullable String reason) {
    if (mapValue != null) {
      return mapValue;
    }
    Shape value = new Shape(this, ".*");
    mapValue = value;
    mapReason = reason;
    if (fields != null) {
      for (Field f : fields.values()) {
        value.merge(f.shape);
      }
      fields = null;
    }
    return value;
  }

  /** The keys of an object that is treated as a record. */
  Map<String, Field> fields() {
    if (fields == null) {
      throw new IllegalStateException("No keys at " + path());
    }
    return fields;
  }

  /** True if all values of the object are of one and the same kind. */
  boolean uniformValueKinds() {
    int kind = 0;
    for (Field f : fields().values()) {
      int k = f.shape.kinds();
      if (k == 0) {
        continue;
      }
      if (Integer.bitCount(k) != 1 || (kind != 0 && k != kind)) {
        return false;
      }
      kind = k;
    }
    return true;
  }

  void merge(Shape o) {
    nulls += o.nulls;
    booleans += o.booleans;
    strings += o.strings;
    integrals += o.integrals;
    floats += o.floats;
    arrays += o.arrays;
    objects += o.objects;
    minInt = Math.min(minInt, o.minInt);
    maxInt = Math.max(maxInt, o.maxInt);
    bigInt |= o.bigInt;

    if (o.element != null) {
      if (element == null) {
        element = o.element;
        element.parent = this;
      } else {
        element.merge(o.element);
      }
    }

    if (o.mapValue != null) {
      collapse(o.mapReason).merge(o.mapValue);
    } else if (o.fields != null) {
      if (mapValue != null) {
        for (Field f : o.fields.values()) {
          mapValue.merge(f.shape);
        }
      } else {
        if (fields == null) {
          fields = new LinkedHashMap<>();
        }
        for (Map.Entry<String, Field> e : o.fields.entrySet()) {
          Field mine = fields.get(e.getKey());
          if (mine == null) {
            e.getValue().shape.parent = this;
            fields.put(e.getKey(), e.getValue());
          } else {
            mine.present += e.getValue().present;
            mine.shape.merge(e.getValue().shape);
          }
        }
      }
    }
  }
}
