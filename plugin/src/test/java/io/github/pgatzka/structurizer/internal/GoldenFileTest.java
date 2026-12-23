package io.github.pgatzka.structurizer.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.pgatzka.structurizer.internal.TypeResolver.RecordModel;
import io.github.pgatzka.structurizer.internal.TypeResolver.Result;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/**
 * Compares complete generated files with the expected files under {@code
 * src/test/resources/golden}.
 */
class GoldenFileTest {

  @Test
  void order() throws IOException {
    InferenceOptions options =
        new InferenceOptions("Order", Set.of("$.labels"), Set.of(), true, 64);
    ShapeReader reader = new ShapeReader(options);
    reader.read(resource("golden/order/input.json"));
    Result result = TypeResolver.resolve(reader, options);

    TreeMap<String, String> actual = new TreeMap<>();
    for (RecordModel model : result.records()) {
      actual.put(model.name(), JavaWriter.write(model, "demo", true));
    }

    assertEquals(Set.of("Address", "Item", "Order"), actual.keySet());
    for (String name : actual.keySet()) {
      assertEquals(resource("golden/order/expected/" + name + ".java.txt"), actual.get(name), name);
    }
    assertEquals(
        resource("golden/order/expected/report.txt"), String.join("\n", result.report()) + "\n");
  }

  private static String resource(String name) throws IOException {
    try (InputStream in = GoldenFileTest.class.getClassLoader().getResourceAsStream(name)) {
      if (in == null) {
        throw new AssertionError("missing test resource " + name);
      }
      return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
    }
  }
}
