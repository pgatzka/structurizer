package io.github.pgatzka.structurizer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.gradle.api.Project;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.testfixtures.ProjectBuilder;
import org.junit.jupiter.api.Test;

class StructurizerPluginTest {

  @Test
  void registersOneTaskPerSchemaWithDefaults() {
    Project project = ProjectBuilder.builder().build();
    project.getPlugins().apply("io.github.pgatzka.structurizer");
    StructurizerExtension extension =
        project.getExtensions().getByType(StructurizerExtension.class);
    extension.getSchemas().register("orders", schema -> schema.getPackageName().set("demo"));

    assertNotNull(project.getTasks().findByName("generatePojos"));
    GeneratePojosTask task =
        (GeneratePojosTask) project.getTasks().getByName("generateOrdersPojos");
    assertEquals("demo", task.getPackageName().get());
    assertEquals("Orders", task.getRootName().get());
    assertEquals(true, task.getDetectMaps().get());
    assertEquals(64, task.getMaxRecordProperties().get());
    assertEquals(false, task.getIgnoreUnknownProperties().get());
    assertTrue(
        task.getOutputDirectory()
            .get()
            .getAsFile()
            .getPath()
            .replace('\\', '/')
            .endsWith("build/generated/sources/structurizer/orders"));
  }

  @Test
  void addsTheOutputToTheMainSourceSet() {
    Project project = ProjectBuilder.builder().build();
    project.getPlugins().apply("java");
    project.getPlugins().apply("io.github.pgatzka.structurizer");
    project
        .getExtensions()
        .getByType(StructurizerExtension.class)
        .getSchemas()
        .register("orders", schema -> schema.getPackageName().set("demo"));

    boolean found =
        project
            .getExtensions()
            .getByType(SourceSetContainer.class)
            .getByName("main")
            .getJava()
            .getSrcDirs()
            .stream()
            .anyMatch(dir ->
                dir.getPath().replace('\\', '/').endsWith("generated/sources/structurizer/orders"));
    assertTrue(found);
  }
}
