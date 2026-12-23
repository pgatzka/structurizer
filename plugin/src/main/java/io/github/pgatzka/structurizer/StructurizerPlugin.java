package io.github.pgatzka.structurizer;

import java.util.Locale;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.Task;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.api.tasks.TaskProvider;

/** Registers the {@code structurizer} extension and one generation task per schema. */
public class StructurizerPlugin implements Plugin<Project> {

  static final String GROUP = "structurizer";

  /** Creates the plugin; called by Gradle. */
  public StructurizerPlugin() {}

  @Override
  public void apply(Project project) {
    StructurizerExtension extension =
        project.getExtensions().create("structurizer", StructurizerExtension.class);

    TaskProvider<Task> generateAll =
        project
            .getTasks()
            .register(
                "generatePojos",
                task -> {
                  task.setGroup(GROUP);
                  task.setDescription("Generates the records of all schemas.");
                });

    extension
        .getSchemas()
        .all(schema -> {
          String name = schema.getName();
          String capitalized = name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1);
          schema.getRootName().convention(capitalized);
          schema.getDetectMaps().convention(true);
          schema.getMaxRecordProperties().convention(64);
          schema.getIgnoreUnknownProperties().convention(false);

          TaskProvider<GeneratePojosTask> generate =
              project
                  .getTasks()
                  .register(
                      "generate" + capitalized + "Pojos",
                      GeneratePojosTask.class,
                      task -> {
                        task.setGroup(GROUP);
                        task.setDescription(
                            "Generates records from the JSON files of schema '" + name + "'.");
                        task.getSources().from(schema.getSources());
                        task.getPackageName().set(schema.getPackageName());
                        task.getRootName().set(schema.getRootName());
                        task.getMapPaths().set(schema.getMapPaths());
                        task.getRecordPaths().set(schema.getRecordPaths());
                        task.getDetectMaps().set(schema.getDetectMaps());
                        task.getMaxRecordProperties().set(schema.getMaxRecordProperties());
                        task.getIgnoreUnknownProperties().set(schema.getIgnoreUnknownProperties());
                        task.getOutputDirectory()
                            .convention(
                                project
                                    .getLayout()
                                    .getBuildDirectory()
                                    .dir("generated/sources/structurizer/" + name));
                        task.getReportFile()
                            .convention(
                                project
                                    .getLayout()
                                    .getBuildDirectory()
                                    .file("reports/structurizer/" + name + ".txt"));
                      });

          generateAll.configure(task -> task.dependsOn(generate));

          project
              .getPluginManager()
              .withPlugin(
                  "java",
                  applied ->
                      project
                          .getExtensions()
                          .getByType(SourceSetContainer.class)
                          .getByName(SourceSet.MAIN_SOURCE_SET_NAME)
                          .getJava()
                          .srcDir(generate.flatMap(GeneratePojosTask::getOutputDirectory)));
        });
  }
}
