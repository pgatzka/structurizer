package io.github.pgatzka.structurizer.attribute

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo
import io.github.pgatzka.structurizer.path.PathType

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.EXISTING_PROPERTY, property = "type", visible = true)
@JsonSubTypes(
    JsonSubTypes.Type(value = ObjectAttribute::class, name = "OBJECT"),
    JsonSubTypes.Type(value = ArrayAttribute::class, name = "ARRAY"),
    JsonSubTypes.Type(value = MapAttribute::class, name = "MAP"),
    JsonSubTypes.Type(
        value = ScalarAttribute::class,
        names = arrayOf("BOOLEAN", "STRING", "NULL", "INTEGER", "LONG", "BIG_INTEGER", "FLOAT", "DOUBLE", "BIG_DECIMAL")
    )
)
interface Attribute {

    val type: PathType

    val path: String

    val required: Boolean

}