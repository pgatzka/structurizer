package io.github.pgatzka.structurizer;

import org.gradle.api.NamedDomainObjectContainer;

/** The {@code structurizer { }} block of a build script. */
public abstract class StructurizerExtension {

  /** Creates the extension; called by Gradle when the plugin is applied. */
  public StructurizerExtension() {}

  /** {@return the schemas to generate records for} */
  public abstract NamedDomainObjectContainer<SchemaSpec> getSchemas();
}
