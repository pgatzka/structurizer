package io.github.pgatzka.structurizer.task

import com.palantir.javapoet.*
import io.github.pgatzka.structurizer.attribute.*
import io.github.pgatzka.structurizer.mapper
import io.github.pgatzka.structurizer.path.PathType
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.*
import javax.lang.model.element.Modifier

abstract class GenerateTask : DefaultTask() {

    companion object {
        private val LIST = ClassName.get(List::class.java)

        private val MAP = ClassName.get(Map::class.java)

        private val STRING = ClassName.get(String::class.java)

        private val OBJECT = ClassName.get(Any::class.java)
    }

    @get:Input
    abstract val sampleName: Property<String>

    @get:Input
    abstract val packageName: Property<String>

    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val structureFile: RegularFileProperty

    @get:Input
    abstract val pathNameOverrides: MapProperty<String, String>

    @get:OutputDirectory
    abstract val targetDirectory: DirectoryProperty

    @TaskAction
    fun execute() {
        val inputFile = structureFile.get().asFile
        val structure = mapper.readValue(inputFile, Attribute::class.java)

        generate(structure)
    }

    private fun generate(structure: Attribute) {
        when (structure) {
            is ObjectAttribute -> {
                generateType(structure)
                structure.properties.values.forEach(::generate)
            }

            is ArrayAttribute -> structure.item?.let(::generate)
            is MapAttribute -> structure.item?.let(::generate)
            else -> Unit
        }
    }

    private fun generateType(structure: ObjectAttribute) {
        val type = TypeSpec
            .classBuilder(classNameOf(structure))
            .addModifiers(Modifier.PUBLIC)

        structure.properties.forEach { (name, attribute) -> generateField(type, name, attribute) }

        JavaFile.builder(packageName.get(), type.build())
            .build()
            .writeTo(targetDirectory.get().asFile)
    }

    private fun generateField(type: TypeSpec.Builder, name: String, attribute: Attribute) {
        val fieldType = javaType(attribute, allowPrimitive = attribute.required)
        val capitalized = name.replaceFirstChar { it.uppercase() }
        val getterPrefix = if (fieldType == TypeName.BOOLEAN) "is" else "get"

        type.addField(FieldSpec.builder(fieldType, name, Modifier.PRIVATE).build())

        type.addMethod(
            MethodSpec.methodBuilder(getterPrefix + capitalized)
                .addModifiers(Modifier.PUBLIC)
                .returns(fieldType)
                .addStatement($$"return this.$N", name)
                .build()
        )

        type.addMethod(
            MethodSpec.methodBuilder("set$capitalized")
                .addModifiers(Modifier.PUBLIC)
                .addParameter(fieldType, name)
                .addStatement($$"this.$N = $N", name, name)
                .build()
        )
    }

    private fun javaType(attribute: Attribute?, allowPrimitive: Boolean): TypeName = when (attribute) {
        null -> OBJECT
        is ObjectAttribute -> classNameOf(attribute)
        is ArrayAttribute -> ParameterizedTypeName.get(LIST, javaType(attribute.item, allowPrimitive = false))
        is MapAttribute -> ParameterizedTypeName.get(MAP, STRING, javaType(attribute.item, allowPrimitive = false))
        is ScalarAttribute -> scalarType(attribute.type).let { if (allowPrimitive) it else it.box() }
        else -> error("Unsupported attribute ${attribute::class.simpleName} at ${attribute.path}")
    }

    private fun scalarType(type: PathType): TypeName = type.typeName ?: error("Non scalar path type $type")

    private fun classNameOf(structure: ObjectAttribute): ClassName =
        ClassName.get(packageName.get(), structure.getClassName(pathNameOverrides.get()))

}