package io.github.pgatzka.structurizer.internal;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Turns JSON keys into Java names. */
final class Names {

  private static final Pattern UUID =
      Pattern.compile(
          "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

  /** Keywords, literals and the names a record component must not have. */
  private static final Set<String> RESERVED_MEMBERS =
      Set.of(
          "abstract",
          "assert",
          "boolean",
          "break",
          "byte",
          "case",
          "catch",
          "char",
          "class",
          "const",
          "continue",
          "default",
          "do",
          "double",
          "else",
          "enum",
          "extends",
          "final",
          "finally",
          "float",
          "for",
          "goto",
          "if",
          "implements",
          "import",
          "instanceof",
          "int",
          "interface",
          "long",
          "native",
          "new",
          "package",
          "private",
          "protected",
          "public",
          "return",
          "short",
          "static",
          "strictfp",
          "super",
          "switch",
          "synchronized",
          "this",
          "throw",
          "throws",
          "transient",
          "try",
          "void",
          "volatile",
          "while",
          "true",
          "false",
          "null",
          "var",
          "yield",
          "record",
          "sealed",
          "permits",
          "non",
          "clone",
          "finalize",
          "getClass",
          "hashCode",
          "notify",
          "notifyAll",
          "toString",
          "wait",
          "equals");

  /** Type names used by the generated code itself. */
  private static final Set<String> RESERVED_TYPES =
      Set.of(
          "Object",
          "String",
          "Boolean",
          "Integer",
          "Long",
          "Double",
          "BigInteger",
          "List",
          "Map",
          "Record",
          "Nullable",
          "NullMarked",
          "JsonProperty",
          "JsonIgnoreProperties",
          "Override",
          "Class",
          "Enum",
          "Number",
          "Void",
          "Math",
          "System",
          "Iterable");

  private Names() {}

  /** A key that looks like data (an id, a date, a UUID) instead of a property name. */
  static boolean isDataLike(String key) {
    return key.isEmpty() || Character.isDigit(key.charAt(0)) || UUID.matcher(key).matches();
  }

  static String member(String key) {
    List<String> words = words(key);
    if (words.isEmpty()) {
      return "value";
    }
    StringBuilder sb = new StringBuilder();
    String first = words.get(0);
    sb.append(isAllUpper(first) ? first.toLowerCase(Locale.ROOT) : lowerFirst(first));
    for (int i = 1; i < words.size(); i++) {
      sb.append(upperFirst(words.get(i)));
    }
    if (!Character.isJavaIdentifierStart(sb.charAt(0))) {
      sb.insert(0, '_');
    }
    String name = sb.toString();
    return RESERVED_MEMBERS.contains(name) ? name + "_" : name;
  }

  static String type(String key) {
    List<String> words = words(key);
    if (words.isEmpty()) {
      return "Value";
    }
    StringBuilder sb = new StringBuilder();
    for (String word : words) {
      sb.append(upperFirst(word));
    }
    if (!Character.isJavaIdentifierStart(sb.charAt(0))) {
      sb.insert(0, '_');
    }
    return sb.toString();
  }

  static boolean isReservedType(String name) {
    return RESERVED_TYPES.contains(name);
  }

  /** Name for one element of a collection that is called {@code plural}. */
  static String singular(String plural) {
    String lower = plural.toLowerCase(Locale.ROOT);
    String result = plural;
    if (lower.endsWith("ies") && plural.length() > 3) {
      result = plural.substring(0, plural.length() - 3) + (isAllUpper(plural) ? "Y" : "y");
    } else if (lower.matches(".*(ss|x|z|ch|sh)es")) {
      result = plural.substring(0, plural.length() - 2);
    } else if (lower.endsWith("s")
        && !lower.endsWith("ss")
        && !lower.endsWith("us")
        && plural.length() > 1) {
      result = plural.substring(0, plural.length() - 1);
    }
    return result;
  }

  private static List<String> words(String key) {
    List<String> words = new ArrayList<>();
    StringBuilder current = new StringBuilder();
    for (int i = 0; i < key.length(); ) {
      int cp = key.codePointAt(i);
      i += Character.charCount(cp);
      if (Character.isLetterOrDigit(cp) && Character.isJavaIdentifierPart(cp)) {
        current.appendCodePoint(cp);
      } else if (current.length() > 0) {
        words.add(current.toString());
        current.setLength(0);
      }
    }
    if (current.length() > 0) {
      words.add(current.toString());
    }
    return words;
  }

  private static boolean isAllUpper(String s) {
    return s.equals(s.toUpperCase(Locale.ROOT)) && !s.equals(s.toLowerCase(Locale.ROOT));
  }

  private static String lowerFirst(String s) {
    return s.substring(0, 1).toLowerCase(Locale.ROOT) + s.substring(1);
  }

  private static String upperFirst(String s) {
    return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
  }
}
