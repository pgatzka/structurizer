package io.github.pgatzka.structurizer;

import javax.inject.Inject;
import org.gradle.api.Named;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.provider.Property;
import org.gradle.api.provider.SetProperty;

/** One set of JSON sample files and the records to generate from it. */
public abstract class SchemaSpec implements Named {

  private final String name;

  /**
   * Creates a schema; called by Gradle when a schema is registered.
   *
   * @param name name of the schema, used in the task name and the output paths
   */
  @Inject
  public SchemaSpec(String name) {
    this.name = name;
  }

  /** {@return the name of the schema} */
  @Override
  public String getName() {
    return name;
  }

  /** {@return the JSON files; all of them are merged into one structure} */
  public abstract ConfigurableFileCollection getSources();

  /** {@return the Java package of the generated records; required} */
  public abstract Property<String> getPackageName();

  /**
   * {@return the name of the record for the root value; defaults to the capitalized schema name}
   */
  public abstract Property<String> getRootName();

  /**
   * {@return the JSON paths of objects that are always a {@code Map<String, V>}, such as {@code
   * $.items[*].attributes}}
   */
  public abstract SetProperty<String> getMapPaths();

  /**
   * {@return the JSON paths of objects that are always a record, whatever the map detection says}
   */
  public abstract SetProperty<String> getRecordPaths();

  /** {@return whether objects that look like maps are detected automatically; defaults to true} */
  public abstract Property<Boolean> getDetectMaps();

  /**
   * {@return the number of keys above which an object whose values are all of one kind becomes a
   * map; defaults to 64}
   */
  public abstract Property<Integer> getMaxRecordProperties();

  /**
   * {@return whether every record gets {@code @JsonIgnoreProperties(ignoreUnknown = true)};
   * defaults to false}
   */
  public abstract Property<Boolean> getIgnoreUnknownProperties();
}
