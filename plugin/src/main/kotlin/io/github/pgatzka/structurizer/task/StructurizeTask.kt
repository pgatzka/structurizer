package io.github.pgatzka.structurizer.task

import io.github.pgatzka.structurizer.attribute.*
import io.github.pgatzka.structurizer.mapper
import io.github.pgatzka.structurizer.path.PathType
import io.github.pgatzka.structurizer.path.VisitedPath
import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.*
import tools.jackson.databind.JsonNode

@CacheableTask
abstract class StructurizeTask : DefaultTask() {

    companion object {

        const val MAP_SUFFIX = ".{}"

        const val ARRAY_SUFFIX = ".[]"

    }

    @get:Input
    abstract val sampleName: Property<String>

    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sampleFile: RegularFileProperty

    @get:Input
    abstract val maps: SetProperty<String>

    @get:OutputFile
    abstract val structureFile: RegularFileProperty

    @TaskAction
    fun execute() {
        val inputFile = sampleFile.get().asFile
        val outputFile = structureFile.get().asFile
        val mapPaths = maps.get()

        logger.info("Structurizing sample '${sampleName.get()}' from file: $inputFile into $outputFile")

        val rootNode = mapper.readTree(inputFile)

        val visitedPaths = mutableMapOf<String, VisitedPath>()
        walk(rootNode, "$", visitedPaths, mapPaths = mapPaths)

        logger.info("Collected ${visitedPaths.size} paths")
        visitedPaths.forEach { (path, visitedPath) ->
            logger.debug("Path: {}, type {}, required: {}", path, visitedPath.types, visitedPath.isRequired())
        }

        logger.info("Writing structure to file: $structureFile")
        mapper.writeValue(outputFile, toAttribute(visitedPaths, "$"))

    }

    private fun toAttribute(paths: Map<String, VisitedPath>, currentPath: String): Attribute {
        val path = paths[currentPath] ?: error("No visited path found for '$currentPath'")

        val type = when {
            path.getType() == PathType.OBJECT && ("$currentPath$MAP_SUFFIX") in paths -> PathType.MAP
            else -> path.getType()
        }

        return when (type) {
            PathType.ARRAY -> ArrayAttribute(
                path.path,
                path.isRequired(),
                childAttribute(paths, "$currentPath$ARRAY_SUFFIX"),
            )

            PathType.MAP -> MapAttribute(
                path.path,
                path.isRequired(),
                childAttribute(paths, "$currentPath$MAP_SUFFIX"),
            )

            PathType.OBJECT -> ObjectAttribute(
                path.path,
                path.isRequired(),
                fieldAttributes(paths, currentPath),
            )

            else -> ScalarAttribute(type, path.path, path.isRequired())
        }
    }

    private fun childAttribute(paths: Map<String, VisitedPath>, childPath: String): Attribute? =
        if (childPath in paths) toAttribute(paths, childPath) else null

    private fun fieldAttributes(paths: Map<String, VisitedPath>, objectPath: String): Map<String, Attribute> =
        paths.filterValues { it.parent?.path == objectPath }.entries.associate { (childKey, _) ->
            childKey.removePrefix("$objectPath.") to toAttribute(paths, childKey)
        }

    private fun walk(
        currentNode: JsonNode,
        currentPath: String,
        visitedPaths: MutableMap<String, VisitedPath>,
        parent: VisitedPath? = null,
        mapPaths: Set<String>
    ) {
        val pathType = PathType.of(currentNode)

        val current = visitedPaths.computeIfAbsent(currentPath) { _ -> VisitedPath.create(currentPath, parent) }

        current.visit(pathType)

        if (currentNode.isObject) {
            if (mapPaths.contains(currentPath)) {
                currentNode.forEachEntry { _, node ->
                    walk(node, "$currentPath$MAP_SUFFIX", visitedPaths, current, mapPaths)
                }
            } else {
                currentNode.forEachEntry { name, node ->
                    walk(node, "$currentPath.${name}", visitedPaths, current, mapPaths)
                }
            }
        }

        if (currentNode.isArray) {
            currentNode.values().forEach { entry ->
                walk(entry, "$currentPath$ARRAY_SUFFIX", visitedPaths, current, mapPaths)
            }
        }

    }

}