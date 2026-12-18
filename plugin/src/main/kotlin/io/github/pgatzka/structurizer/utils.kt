package io.github.pgatzka.structurizer

import tools.jackson.databind.DeserializationFeature
import tools.jackson.databind.SerializationFeature
import tools.jackson.module.kotlin.jsonMapper
import tools.jackson.module.kotlin.kotlinModule
import java.util.*

fun String.capitalizeFirst(): String =
    replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }

val mapper = jsonMapper {
    addModule(kotlinModule())
    enable(SerializationFeature.INDENT_OUTPUT)
    enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
}