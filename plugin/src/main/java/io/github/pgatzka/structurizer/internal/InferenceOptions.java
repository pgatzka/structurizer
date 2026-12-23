package io.github.pgatzka.structurizer.internal;

import java.util.Set;

/** Settings of one schema that influence type inference. */
public record InferenceOptions(
    String rootName,
    Set<String> mapPaths,
    Set<String> recordPaths,
    boolean detectMaps,
    int maxRecordProperties) {

  /** Objects with this many keys of one kind, each present in few objects, are maps. */
  static final int SPARSE_MIN_KEYS = 8;

  static final double SPARSE_MAX_PRESENCE = 0.25;

  /** Above this many distinct keys an object becomes a map even if its values differ in kind. */
  int hardKeyLimit() {
    return Math.max(512, maxRecordProperties * 4);
  }
}
