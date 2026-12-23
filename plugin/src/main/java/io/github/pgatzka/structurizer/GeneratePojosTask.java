package io.github.pgatzka.structurizer;

import io.github.pgatzka.structurizer.internal.InferenceOptions;
import io.github.pgatzka.structurizer.internal.JavaWriter;
import io.github.pgatzka.structurizer.internal.ShapeReader;
import io.github.pgatzka.structurizer.internal.TypeResolver;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javax.inject.Inject;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.FileSystemOperations;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.provider.SetProperty;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.SkipWhenEmpty;
import org.gradle.api.tasks.TaskAction;

/** Generates Java records from JSON sample files. */
@CacheableTask
public abstract class GeneratePojosTask extends DefaultTask {

  /** Creates the task; called by Gradle. */
  public GeneratePojosTask() {}

  /** {@return the JSON files to read; all of them are merged into one structure} */
  @InputFiles
  @SkipWhenEmpty
  @PathSensitive(PathSensitivity.NAME_ONLY)
  public abstract ConfigurableFileCollection getSources();

  /** {@return the Java package of the generated records} */
  @Input
  public abstract Property<String> getPackageName();

  /** {@return the name of the record for the root value} */
  @Input
  public abstract Property<String> getRootName();

  /** {@return the JSON paths of objects that are always a map} */
  @Input
  public abstract SetProperty<String> getMapPaths();

  /** {@return the JSON paths of objects that are always a record} */
  @Input
  public abstract SetProperty<String> getRecordPaths();

  /** {@return whether objects that look like maps are detected automatically} */
  @Input
  public abstract Property<Boolean> getDetectMaps();

  /**
   * {@return the number of keys above which an object whose values are all of one kind becomes a
   * map}
   */
  @Input
  public abstract Property<Integer> getMaxRecordProperties();

  /** {@return whether every record ignores unknown JSON properties} */
  @Input
  public abstract Property<Boolean> getIgnoreUnknownProperties();

  /** {@return the directory the record sources are written to} */
  @OutputDirectory
  public abstract DirectoryProperty getOutputDirectory();

  /** {@return the report file listing every JSON path with the Java type chosen for it} */
  @OutputFile
  public abstract RegularFileProperty getReportFile();

  /** {@return the Gradle service used to clear the output directory} */
  @Inject
  protected abstract FileSystemOperations getFileSystemOperations();

  @TaskAction
  void generate() {
    InferenceOptions options =
        new InferenceOptions(
            getRootName().get(),
            getMapPaths().get(),
            getRecordPaths().get(),
            getDetectMaps().get(),
            getMaxRecordProperties().get());

    // The order of the files decides the order of the record components.
    List<File> files = new ArrayList<>(getSources().getFiles());
    files.sort(Comparator.comparing(File::getName).thenComparing(File::getPath));

    ShapeReader reader = new ShapeReader(options);
    for (File file : files) {
      try {
        reader.read(file);
      } catch (IOException e) {
        throw new GradleException("Cannot read JSON from " + file + ": " + e.getMessage(), e);
      }
    }

    TypeResolver.Result result;
    try {
      result = TypeResolver.resolve(reader, options);
    } catch (IllegalStateException e) {
      throw new GradleException(String.valueOf(e.getMessage()), e);
    }

    File outputDirectory = getOutputDirectory().get().getAsFile();
    getFileSystemOperations().delete(spec -> spec.delete(outputDirectory));
    String packageName = getPackageName().get();
    Path packageDirectory = outputDirectory.toPath().resolve(packageName.replace('.', '/'));
    try {
      Files.createDirectories(packageDirectory);
      for (TypeResolver.RecordModel model : result.records()) {
        String source = JavaWriter.write(model, packageName, getIgnoreUnknownProperties().get());
        Files.writeString(
            packageDirectory.resolve(model.name() + ".java"), source, StandardCharsets.UTF_8);
      }
      Path report = getReportFile().get().getAsFile().toPath();
      Files.createDirectories(report.getParent());
      Files.writeString(report, String.join("\n", result.report()) + "\n", StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }

    if (result.records().isEmpty()) {
      getLogger()
          .warn("No records generated: the root value is a {}, not an object.", result.rootType());
    }
    for (String note : result.notes()) {
      getLogger().lifecycle("structurizer: {}", note);
    }
    getLogger()
        .info("Generated {} records, root type {}.", result.records().size(), result.rootType());
  }
}
