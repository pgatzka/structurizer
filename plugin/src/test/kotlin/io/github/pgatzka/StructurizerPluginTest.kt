package io.github.pgatzka

import org.gradle.testfixtures.ProjectBuilder
import kotlin.test.Test
import kotlin.test.assertNotNull

class StructurizerPluginTest {
    @Test fun `plugin registers task`() {
        val project = ProjectBuilder.builder().build()
        project.pluginManager.apply("io.github.pgatzka.structurizer")

        assertNotNull(project.tasks.findByName("greeting"))
    }

    @Test fun `task action runs`() {
        val project = ProjectBuilder.builder().build()
        project.pluginManager.apply("io.github.pgatzka.structurizer")

        val task = project.tasks.getByName("greeting")
        task.actions.forEach { it.execute(task) }
    }
}
