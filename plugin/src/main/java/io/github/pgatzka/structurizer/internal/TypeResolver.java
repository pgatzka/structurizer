package io.github.pgatzka.structurizer.internal;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** Decides the Java type of every position of a {@link Shape} tree and builds the record models. */
public final class TypeResolver {

  /** One record component. {@code type} is complete source text, including {@code @Nullable}. */
  public record Component(String jsonName, String javaName, String type) {}

  public record RecordModel(String name, List<Component> components) {}

  /**
   * The outcome of resolving one schema.
   *
   * @param rootType Java type of the root value
   * @param records all records to generate
   * @param report one line per JSON path with its type and the reason for it
   * @param notes the report lines worth showing to the user: maps and mixed types
   */
  public record Result(
      String rootType, List<RecordModel> records, List<String> report, List<String> notes) {}

  private record Ref(String type, @Nullable String primitive, boolean nullable) {
    String asField() {
      return nullable ? "@Nullable " + type : (primitive != null ? primitive : type);
    }

    String asArgument() {
      return nullable ? "@Nullable " + type : type;
    }
  }

  private static final int MAX_COMPONENT_SLOTS = 255;

  private final InferenceOptions options;
  private final String rootTypeName;
  private final Map<String, RecordModel> recordsByLowerName = new LinkedHashMap<>();
  private final List<String> report = new ArrayList<>();
  private final List<String> notes = new ArrayList<>();

  /** Type names of the records whose fields are being resolved right now, outermost first. */
  private final List<String> enclosing = new ArrayList<>();

  /** Type names that were found nested in a record of the same name. */
  private final Set<String> nestedInThemselves = new HashSet<>();

  /** Records that had to get a name of their own because of such nesting. */
  private final Set<String> recursiveRecords = new HashSet<>();

  private TypeResolver(InferenceOptions options) {
    this.options = options;
    this.rootTypeName = Names.type(options.rootName());
  }

  public static Result resolve(ShapeReader reader, InferenceOptions options) {
    TypeResolver resolver = new TypeResolver(options);
    Ref root = resolver.resolve(reader.root(), options.rootName(), options.rootName(), false, true);
    return new Result(
        root.asArgument(),
        List.copyOf(resolver.recordsByLowerName.values()),
        List.copyOf(resolver.report),
        List.copyOf(resolver.notes));
  }

  private Ref resolve(Shape s, String hint, String ownerHint, boolean missing, boolean root) {
    int line = report.size();
    report.add(null);
    String path = s.path();
    boolean nullable = s.nulls > 0 || missing;
    int kinds = s.kinds();

    Ref ref;
    String note = null;
    boolean noteworthy = false;
    if (kinds == 0) {
      ref = new Ref("Object", null, nullable);
      note = s.nulls > 0 ? "only null seen" : "no value seen";
    } else if (Integer.bitCount(kinds) > 1) {
      ref = new Ref("Object", null, nullable);
      note = "mixed: " + kindNames(kinds);
      noteworthy = true;
    } else if (kinds == Shape.BOOLEAN) {
      ref = new Ref("Boolean", "boolean", nullable);
    } else if (kinds == Shape.STRING) {
      ref = new Ref("String", null, nullable);
    } else if (kinds == Shape.NUMBER) {
      ref = number(s, nullable);
    } else if (kinds == Shape.ARRAY) {
      Ref element =
          resolve(s.element(), root ? hint : Names.singular(hint), ownerHint, false, root);
      ref = new Ref("List<" + element.asArgument() + ">", null, nullable);
    } else {
      String mapReason = decideMap(s, path);
      if (s.mapValue != null) {
        Ref value = resolve(s.mapValue, root ? hint : Names.singular(hint), ownerHint, false, root);
        ref = new Ref("Map<String, " + value.asArgument() + ">", null, nullable);
        note = "map: " + mapReason;
        noteworthy = true;
      } else {
        ref = new Ref(record(s, path, hint, ownerHint, root), null, nullable);
        if (recursiveRecords.contains(ref.type())) {
          note =
              "record: nested in itself with a different shape at each level, so each level gets its own record";
          noteworthy = true;
        } else {
          note = "record";
        }
      }
    }

    StringBuilder text = new StringBuilder(path).append(" : ").append(ref.asField());
    if (missing) {
      text.append(" (key not always present)");
    }
    if (note != null) {
      text.append(" (").append(note).append(')');
    }
    report.set(line, text.toString());
    if (noteworthy) {
      notes.add(text.toString());
    }
    return ref;
  }

  private static Ref number(Shape s, boolean nullable) {
    if (s.floats > 0) {
      return new Ref("Double", "double", nullable);
    }
    if (s.bigInt) {
      return new Ref("BigInteger", null, nullable);
    }
    if (s.minInt >= Integer.MIN_VALUE && s.maxInt <= Integer.MAX_VALUE) {
      return new Ref("Integer", "int", nullable);
    }
    return new Ref("Long", "long", nullable);
  }

  /** Turns the object into a map if configuration or heuristic say so, and returns the reason. */
  private @Nullable String decideMap(Shape s, String path) {
    if (s.mapValue != null) {
      return s.mapReason;
    }
    String reason = null;
    if (options.mapPaths().contains(path)) {
      reason = "listed in mapPaths";
    } else if (s.forcedRecord || options.recordPaths().contains(path)) {
      return null;
    } else if (s.fields().isEmpty()) {
      reason = "no keys seen";
    } else if (options.detectMaps()) {
      reason = heuristic(s);
    }
    if (reason != null) {
      s.collapse(reason);
    }
    return reason;
  }

  private @Nullable String heuristic(Shape s) {
    int size = s.fields().size();
    if (s.fields().keySet().stream().allMatch(Names::isDataLike)) {
      return "all keys look like data (leading digit or UUID)";
    }
    if (size > options.hardKeyLimit()) {
      return "more than " + options.hardKeyLimit() + " distinct keys";
    }
    if (!s.uniformValueKinds()) {
      return null;
    }
    if (size > options.maxRecordProperties()) {
      return "more than "
          + options.maxRecordProperties()
          + " distinct keys with values of one kind";
    }
    if (size >= InferenceOptions.SPARSE_MIN_KEYS && s.objects >= 2) {
      double presence = 0;
      for (Shape.Field f : s.fields().values()) {
        presence += (double) f.present / s.objects;
      }
      if (presence / size <= InferenceOptions.SPARSE_MAX_PRESENCE) {
        return size + " keys with values of one kind, each present in few objects";
      }
    }
    return null;
  }

  private String record(Shape s, String path, String hint, String ownerHint, boolean root) {
    List<Component> components = new ArrayList<>();
    Set<String> used = new HashSet<>();
    int slots = 0;
    String base = root ? rootTypeName : Names.type(hint);
    if (enclosing.contains(base)) {
      nestedInThemselves.add(base);
    }
    enclosing.add(base);
    for (Map.Entry<String, Shape.Field> e : s.fields().entrySet()) {
      Shape.Field field = e.getValue();
      Ref ref = resolve(field.shape, e.getKey(), hint, field.present < s.objects, false);
      String type = ref.asField();
      slots += type.equals("long") || type.equals("double") ? 2 : 1;
      components.add(new Component(e.getKey(), unique(Names.member(e.getKey()), used), type));
    }
    enclosing.remove(enclosing.size() - 1);
    if (slots > MAX_COMPONENT_SLOTS) {
      throw new IllegalStateException(
          "The object at "
              + path
              + " has "
              + components.size()
              + " properties, more than a Java record can hold. Add \""
              + path
              + "\" to mapPaths to treat it as a map.");
    }
    String name = assignName(hint, ownerHint, List.copyOf(components), root);
    if (nestedInThemselves.contains(base) && !name.equals(base)) {
      recursiveRecords.add(name);
    }
    return name;
  }

  private static String unique(String name, Set<String> used) {
    String candidate = name;
    for (int n = 2; !used.add(candidate); n++) {
      candidate = name + n;
    }
    return candidate;
  }

  private String assignName(
      String hint, String ownerHint, List<Component> components, boolean root) {
    if (root) {
      recordsByLowerName.put(lower(rootTypeName), new RecordModel(rootTypeName, components));
      return rootTypeName;
    }
    String base = Names.type(hint);
    if (Names.isReservedType(base)) {
      base += "Data";
    }
    String owned = Names.type(ownerHint) + base;
    for (int n = 0; ; n++) {
      String candidate = n == 0 ? base : n == 1 ? owned : base + n;
      String key = lower(candidate);
      if (key.equals(lower(rootTypeName))) {
        continue;
      }
      RecordModel existing = recordsByLowerName.get(key);
      if (existing == null) {
        recordsByLowerName.put(key, new RecordModel(candidate, components));
        return candidate;
      }
      if (existing.components().equals(components)) {
        return existing.name();
      }
    }
  }

  private static String lower(String s) {
    return s.toLowerCase(Locale.ROOT);
  }

  private static String kindNames(int kinds) {
    List<String> names = new ArrayList<>();
    if ((kinds & Shape.BOOLEAN) != 0) names.add("boolean");
    if ((kinds & Shape.STRING) != 0) names.add("string");
    if ((kinds & Shape.NUMBER) != 0) names.add("number");
    if ((kinds & Shape.ARRAY) != 0) names.add("array");
    if ((kinds & Shape.OBJECT) != 0) names.add("object");
    return String.join(", ", names);
  }
}
