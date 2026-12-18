package io.github.pgatzka.structurizer

import io.github.pgatzka.structurizer.extensioin.StructurizerExtension
import io.github.pgatzka.structurizer.task.GenerateTask
import io.github.pgatzka.structurizer.task.StructurizeTask
import org.gradle.api.Plugin
import org.gradle.api.Project

class StructurizerPlugin : Plugin<Project> {

    override fun apply(project: Project) {
        val extension = project.extensions.create("structurizer", StructurizerExtension::class.java)

        project.tasks.register("structurizeAll") { task ->
            task.group = "structurizer"
            task.dependsOn(project.tasks.withType(StructurizeTask::class.java))
        }

        project.tasks.register("generateAll") { task ->
            task.group = "structurizer"
            task.dependsOn(project.tasks.withType(GenerateTask::class.java))
        }

        extension.samples.all { sample ->
            val structureFile = project.layout.buildDirectory.file("generated/resources/${sample.name}.json")
            val capitalizedName = sample.name.capitalizeFirst()

            val structurizeTask = project.tasks.register(
                "structurize$capitalizedName",
                StructurizeTask::class.java
            ) { task ->
                task.sampleName.convention(sample.name)
                task.sampleFile.convention(sample.sampleFile)
                task.maps.convention(sample.maps)
                task.structureFile.convention(structureFile)
            }
            project.tasks.register("generate$capitalizedName", GenerateTask::class.java) { task ->
                task.sampleName.convention(sample.name)
                task.structureFile.convention(structureFile)
                task.packageName.convention(sample.packageName)
                task.pathNameOverrides.convention(sample.pathNameOverrides)
                task.targetDirectory.convention(project.layout.buildDirectory.dir("generated/sources/${sample.name}"))
                task.dependsOn(structurizeTask)
            }
        }
    }

}