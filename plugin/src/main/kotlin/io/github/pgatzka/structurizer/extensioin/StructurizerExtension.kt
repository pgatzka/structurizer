package io.github.pgatzka.structurizer.extensioin

import org.gradle.api.NamedDomainObjectContainer

interface StructurizerExtension {

    val samples: NamedDomainObjectContainer<Sample>

}