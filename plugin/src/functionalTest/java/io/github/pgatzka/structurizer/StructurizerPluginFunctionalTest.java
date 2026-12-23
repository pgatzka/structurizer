package io.github.pgatzka.structurizer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StructurizerPluginFunctionalTest {

  private static final String JSON =
      """
      {
        "id": 1,
        "big": 5000000000,
        "price": 9.5,
        "first-name": "Ada",
        "note": null,
        "tags": ["a", null],
        "address": {"street": "Main", "zip": null},
        "items": [
          {"sku": "a", "count": 1},
          {"sku": "b", "count": 2, "discount": 0.5}
        ],
        "stock": {"1001": 5, "1002": 7},
        "labels": {"en": "x", "de": "y"}
      }
      """;

  private static final String MAIN =
      """
      package demo;

      import com.fasterxml.jackson.databind.ObjectMapper;
      import java.io.File;

      public class Main {
          public static void main(String[] args) throws Exception {
              Order order = new ObjectMapper().readValue(new File(args[0]), Order.class);
              long big = order.big();
              Integer stock = order.stock().get("1002");
              Double discount = order.items().get(1).discount();
              System.out.println(
                      "ROUNDTRIP " + order.firstName() + " " + big + " " + stock + " " + discount
                              + " " + order.items().get(0).discount() + " " + order.labels().get("de")
                              + " " + order.tags() + " " + order.address().street());
          }
      }
      """;

  private static final String GROOVY_BUILD =
      """
      plugins {
          id 'java'
          id 'io.github.pgatzka.structurizer'
      }
      repositories {
          mavenCentral()
      }
      dependencies {
          implementation 'com.fasterxml.jackson.core:jackson-databind:2.23.1'
          implementation 'org.jspecify:jspecify:1.0.1'
      }
      structurizer {
          schemas {
              orders {
                  sources.from('data/order.json')
                  packageName = 'demo'
                  rootName = 'Order'
                  mapPaths.add('$.labels')
              }
          }
      }
      tasks.withType(JavaCompile).configureEach {
          options.compilerArgs.addAll(['-Xlint:all', '-Werror'])
      }
      tasks.register('roundTrip', JavaExec) {
          classpath = sourceSets.main.runtimeClasspath
          mainClass = 'demo.Main'
          args file('data/order.json').absolutePath
      }
      """;

  private static final String KOTLIN_BUILD =
      """
      plugins {
          java
          id("io.github.pgatzka.structurizer")
      }
      repositories {
          mavenCentral()
      }
      dependencies {
          implementation("com.fasterxml.jackson.core:jackson-databind:2.23.1")
          implementation("org.jspecify:jspecify:1.0.1")
      }
      structurizer {
          schemas {
              register("orders") {
                  sources.from("data/order.json")
                  packageName = "demo"
                  rootName = "Order"
                  mapPaths.add("\\$.labels")
                  ignoreUnknownProperties = true
              }
          }
      }
      """;

  @TempDir File projectDir;

  @BeforeEach
  void writeProject() throws IOException {
    write(
        "settings.gradle",
        "rootProject.name = 'demo'\nbuildCache { local { directory = file('build-cache') } }\n");
    write("data/order.json", JSON);

    // The plugin runs in the daemon that TestKit starts, so its coverage is recorded there.
    String agent = System.getProperty("structurizer.jacoco.agent");
    String destfile = System.getProperty("structurizer.jacoco.destfile");
    if (agent != null && destfile != null) {
      write(
          "gradle.properties",
          "org.gradle.jvmargs=\"-javaagent:"
              + agent.replace('\\', '/')
              + "=destfile="
              + destfile.replace('\\', '/')
              + ",append=true,includes=io.github.pgatzka.*\"\n");
    }
  }

  @Test
  void generatesCompilesAndDeserializes() throws IOException {
    write("build.gradle", GROOVY_BUILD);
    write("src/main/java/demo/Main.java", MAIN);

    BuildResult result = run("roundTrip");

    assertEquals(TaskOutcome.SUCCESS, result.task(":generateOrdersPojos").getOutcome());
    assertTrue(
        result.getOutput().contains("ROUNDTRIP Ada 5000000000 7 0.5 null y [a, null] Main"),
        result.getOutput());
    assertTrue(
        result
            .getOutput()
            .contains("structurizer: $.labels : Map<String, String> (map: listed in mapPaths)"));

    Path generated =
        projectDir.toPath().resolve("build/generated/sources/structurizer/orders/demo");
    try (Stream<Path> files = Files.list(generated)) {
      assertEquals(
          List.of("Address.java", "Item.java", "Order.java"),
          files.map(p -> p.getFileName().toString()).sorted().toList());
    }
    String order = Files.readString(generated.resolve("Order.java"));
    assertTrue(order.contains("@JsonProperty(\"first-name\") String firstName"), order);
    assertTrue(order.contains("Map<String, Integer> stock"), order);
    assertFalse(order.contains("JsonIgnoreProperties"), order);

    String report =
        Files.readString(projectDir.toPath().resolve("build/reports/structurizer/orders.txt"));
    assertTrue(
        report.contains("$.items[*].discount : @Nullable Double (key not always present)"), report);
  }

  @Test
  void isUpToDateAndRegeneratesWhenTheJsonChanges() throws IOException {
    write("build.gradle", GROOVY_BUILD);

    assertEquals(
        TaskOutcome.SUCCESS, run("generatePojos").task(":generateOrdersPojos").getOutcome());
    assertEquals(
        TaskOutcome.UP_TO_DATE, run("generatePojos").task(":generateOrdersPojos").getOutcome());

    write("data/order.json", "{\"id\": 1.5}");
    assertEquals(
        TaskOutcome.SUCCESS, run("generatePojos").task(":generateOrdersPojos").getOutcome());

    Path generated =
        projectDir.toPath().resolve("build/generated/sources/structurizer/orders/demo");
    assertTrue(Files.readString(generated.resolve("Order.java")).contains("double id"));
    assertFalse(Files.exists(generated.resolve("Item.java")), "stale records are removed");
  }

  @Test
  void outputComesFromTheBuildCache() throws IOException {
    write("build.gradle", GROOVY_BUILD);

    assertEquals(
        TaskOutcome.SUCCESS,
        run("generatePojos", "--build-cache").task(":generateOrdersPojos").getOutcome());
    deleteRecursively(projectDir.toPath().resolve("build"));
    assertEquals(
        TaskOutcome.FROM_CACHE,
        run("generatePojos", "--build-cache").task(":generateOrdersPojos").getOutcome());
    assertTrue(
        Files.exists(
            projectDir
                .toPath()
                .resolve("build/generated/sources/structurizer/orders/demo/Order.java")));
  }

  @Test
  void reusesTheConfigurationCache() throws IOException {
    write("build.gradle", GROOVY_BUILD);

    run("compileJava", "--configuration-cache");
    BuildResult second = run("compileJava", "--configuration-cache");

    assertTrue(second.getOutput().contains("Reusing configuration cache."), second.getOutput());
    assertEquals(TaskOutcome.UP_TO_DATE, second.task(":generateOrdersPojos").getOutcome());
  }

  @Test
  void worksWithTheKotlinDsl() throws IOException {
    write("build.gradle.kts", KOTLIN_BUILD);

    BuildResult result = run("compileJava");

    assertEquals(TaskOutcome.SUCCESS, result.task(":generateOrdersPojos").getOutcome());
    assertEquals(TaskOutcome.SUCCESS, result.task(":compileJava").getOutcome());
    String order =
        Files.readString(
            projectDir
                .toPath()
                .resolve("build/generated/sources/structurizer/orders/demo/Order.java"));
    assertTrue(order.contains("Map<String, String> labels"), order);
    assertTrue(order.contains("@JsonIgnoreProperties(ignoreUnknown = true)"), order);
  }

  @Test
  void failsWithAClearMessageWhenThePackageIsMissing() throws IOException {
    write(
        "build.gradle",
        """
        plugins { id 'io.github.pgatzka.structurizer' }
        structurizer { schemas { orders { sources.from('data/order.json') } } }
        """);

    BuildResult result = runner("generatePojos").buildAndFail();

    assertTrue(result.getOutput().contains("packageName"), result.getOutput());
  }

  private BuildResult run(String... arguments) {
    return runner(arguments).build();
  }

  private GradleRunner runner(String... arguments) {
    List<String> all = new ArrayList<>(List.of(arguments));
    all.add("--stacktrace");
    return GradleRunner.create()
        .withProjectDir(projectDir)
        .withPluginClasspath()
        .withArguments(all)
        .forwardOutput();
  }

  private void write(String path, String content) throws IOException {
    Path file = projectDir.toPath().resolve(path);
    Files.createDirectories(file.getParent());
    Files.writeString(file, content);
  }

  private static void deleteRecursively(Path directory) throws IOException {
    try (Stream<Path> paths = Files.walk(directory)) {
      for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
        Files.delete(path);
      }
    }
  }
}
