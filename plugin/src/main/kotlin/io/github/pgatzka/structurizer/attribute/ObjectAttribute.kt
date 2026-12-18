package io.github.pgatzka.structurizer.attribute

import io.github.pgatzka.structurizer.capitalizeFirst
import io.github.pgatzka.structurizer.path.PathType
import io.github.pgatzka.structurizer.task.StructurizeTask
import org.gradle.internal.impldep.com.thoughtworks.qdox.model.JavaSource
import javax.lang.model.SourceVersion

data class ObjectAttribute(
    override val path: String,
    override val required: Boolean,
    val properties: Map<String, Attribute>
) : Attribute {

    override val type: PathType get() = PathType.OBJECT

    fun getClassName(pathNameOverrides: Map<String, String>): String {
        if(pathNameOverrides.containsKey(path)) {
            return pathNameOverrides[path]!!
        }

        val name = path.substringAfterLast(".").capitalizeFirst()


        if(name == "$" || !SourceVersion.isName(path)){
            error("Path '$path' cannot be converted to a valid class name, override is required")
        }

        return name
    }

}