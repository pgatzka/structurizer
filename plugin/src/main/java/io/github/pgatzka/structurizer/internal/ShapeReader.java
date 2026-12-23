package io.github.pgatzka.structurizer.internal;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.core.StreamReadConstraints;
import java.io.File;
import java.io.IOException;
import org.jspecify.annotations.Nullable;

/** Reads JSON as a token stream and merges everything it sees into one {@link Shape} tree. */
public final class ShapeReader {

  private final InferenceOptions options;
  private final JsonFactory factory;
  private final Shape root = new Shape(null, "$");

  public ShapeReader(InferenceOptions options) {
    this.options = options;
    this.factory =
        JsonFactory.builder()
            // Map-like objects can have millions of distinct keys.
            .disable(JsonFactory.Feature.INTERN_FIELD_NAMES)
            .streamReadConstraints(
                StreamReadConstraints.builder()
                    .maxStringLength(Integer.MAX_VALUE)
                    .maxNameLength(Integer.MAX_VALUE)
                    .build())
            .build();
  }

  Shape root() {
    return root;
  }

  /** Reads one file, which may hold several root values one after the other. */
  public void read(File file) throws IOException {
    try (JsonParser parser = factory.createParser(file)) {
      readAll(parser);
    }
  }

  public void read(String json) throws IOException {
    try (JsonParser parser = factory.createParser(json)) {
      readAll(parser);
    }
  }

  private void readAll(JsonParser parser) throws IOException {
    JsonToken token;
    while ((token = parser.nextToken()) != null) {
      value(parser, root, token);
    }
  }

  private void value(JsonParser p, Shape s, JsonToken token) throws IOException {
    switch (token) {
      case VALUE_NULL -> s.nulls++;
      case VALUE_TRUE, VALUE_FALSE -> s.booleans++;
      case VALUE_STRING -> s.strings++;
      case VALUE_NUMBER_FLOAT -> s.floats++;
      case VALUE_NUMBER_INT -> {
        s.integrals++;
        if (p.getNumberType() == JsonParser.NumberType.BIG_INTEGER) {
          s.bigInt = true;
        } else {
          long v = p.getLongValue();
          s.minInt = Math.min(s.minInt, v);
          s.maxInt = Math.max(s.maxInt, v);
        }
      }
      case START_ARRAY -> {
        s.arrays++;
        Shape element = s.element();
        JsonToken t;
        while ((t = p.nextToken()) != JsonToken.END_ARRAY) {
          value(p, element, t);
        }
      }
      case START_OBJECT -> object(p, s);
      default ->
          throw new IOException("Unexpected JSON token " + token + " at " + p.currentLocation());
    }
  }

  private void object(JsonParser p, Shape s) throws IOException {
    if (s.fields == null && s.mapValue == null) {
      init(s);
    }
    s.objects++;
    while (p.nextToken() == JsonToken.FIELD_NAME) {
      Shape target = s.mapValue;
      if (target == null) {
        String name = p.currentName();
        Shape.Field field = s.fields().get(name);
        if (field == null) {
          field = new Shape.Field(new Shape(s, Shape.fieldSegment(name)));
          s.fields().put(name, field);
          String reason = tooManyKeys(s);
          if (reason != null) {
            s.collapse(reason);
          }
        }
        if (s.mapValue != null) {
          target = s.mapValue;
        } else {
          field.present++;
          target = field.shape;
        }
      }
      value(p, target, p.nextToken());
    }
  }

  private void init(Shape s) {
    String path = s.path();
    if (options.mapPaths().contains(path)) {
      s.collapse("listed in mapPaths");
    } else {
      s.fields = new java.util.LinkedHashMap<>();
      s.forcedRecord = options.recordPaths().contains(path);
    }
  }

  /** Collapsing while reading keeps memory bounded for objects with very many distinct keys. */
  private @Nullable String tooManyKeys(Shape s) {
    if (s.forcedRecord || !options.detectMaps()) {
      return null;
    }
    int size = s.fields().size();
    if (size > options.hardKeyLimit()) {
      return "more than " + options.hardKeyLimit() + " distinct keys";
    }
    if (size > options.maxRecordProperties() && s.uniformValueKinds()) {
      return "more than "
          + options.maxRecordProperties()
          + " distinct keys with values of one kind";
    }
    return null;
  }
}
