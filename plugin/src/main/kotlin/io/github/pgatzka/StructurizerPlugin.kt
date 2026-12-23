package io.github.pgatzka

import org.gradle.api.Plugin
import org.gradle.api.Project

class StructurizerPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.tasks.register("greeting") { task ->
            task.doLast {
                println("Hello from plugin 'io.github.pgatzka.structurizer'")
            }
        }
    }
}
