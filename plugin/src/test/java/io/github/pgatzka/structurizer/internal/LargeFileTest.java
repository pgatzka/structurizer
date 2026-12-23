package io.github.pgatzka.structurizer.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.pgatzka.structurizer.internal.TypeResolver.RecordModel;
import io.github.pgatzka.structurizer.internal.TypeResolver.Result;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Reads a JSON file far larger than the heap. Run with {@code ./gradlew largeFileTest}, which
 * limits the heap; the size comes from the system property {@code
 * structurizer.largeFile.megabytes}.
 */
@Tag("large")
class LargeFileTest {

  @Test
  void infersAFileMuchLargerThanTheHeap(@TempDir Path directory) throws IOException {
    long megabytes = Long.getLong("structurizer.largeFile.megabytes", 300);
    long target = megabytes * 1024 * 1024;
    Path file = directory.resolve("large.json");

    long events = 0;
    long users = 0;
    try (BufferedWriter out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
      long written = 0;
      // A map with a distinct key per entry: must not be remembered key by key.
      out.write("{\"users\":{");
      while (written < target / 2) {
        String entry =
            (users == 0 ? "" : ",")
                + "\"u"
                + users
                + "\":{\"id\":"
                + users
                + ",\"name\":\"user "
                + users
                + "\",\"score\":"
                + (users % 7 == 0 ? "null" : users + ".5")
                + ",\"tags\":[\"a\",\"b\"]}";
        out.write(entry);
        written += entry.length();
        users++;
      }
      out.write("},\"events\":[");
      while (written < target) {
        String entry =
            (events == 0 ? "" : ",")
                + "{\"seq\":"
                + (5_000_000_000L + events)
                + ",\"kind\":\"click\",\"payload\":{\"x\":"
                + events % 1920
                + ",\"y\":"
                + events % 1080
                + (events % 3 == 0 ? ",\"note\":\"every third\"" : "")
                + "}}";
        out.write(entry);
        written += entry.length();
        events++;
      }
      out.write("]}");
    }
    long size = Files.size(file);
    long heap = Runtime.getRuntime().maxMemory();
    System.out.printf(
        "large file: %d MB, %d users, %d events, max heap %d MB%n",
        size >> 20, users, events, heap >> 20);
    assertTrue(size > heap, "the file must be larger than the heap to prove anything");

    InferenceOptions options = new InferenceOptions("Root", Set.of(), Set.of(), true, 64);
    ShapeReader reader = new ShapeReader(options);
    reader.read(file.toFile());
    Result result = TypeResolver.resolve(reader, options);

    assertEquals(
        List.of("Event", "Payload", "Root", "User"),
        result.records().stream().map(RecordModel::name).sorted().toList());
    RecordModel root = record(result, "Root");
    assertEquals("Map<String, User>", root.components().get(0).type());
    assertEquals("List<Event>", root.components().get(1).type());
    assertEquals(
        List.of("int id", "String name", "@Nullable Double score", "List<String> tags"),
        signature(record(result, "User")));
    assertEquals(
        List.of("long seq", "String kind", "Payload payload"), signature(record(result, "Event")));
    assertEquals(
        List.of("int x", "int y", "@Nullable String note"), signature(record(result, "Payload")));
  }

  private static RecordModel record(Result result, String name) {
    return result.records().stream().filter(r -> r.name().equals(name)).findFirst().orElseThrow();
  }

  private static List<String> signature(RecordModel model) {
    return model.components().stream().map(c -> c.type() + " " + c.javaName()).toList();
  }
}
