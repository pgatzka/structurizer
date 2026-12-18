package io.github.pgatzka.structurizer.extensioin

import org.gradle.api.Named
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty

interface Sample : Named {

    val sampleFile: RegularFileProperty

    val maps: SetProperty<String>

    val pathNameOverrides: MapProperty<String, String>

    val packageName: Property<String>

}