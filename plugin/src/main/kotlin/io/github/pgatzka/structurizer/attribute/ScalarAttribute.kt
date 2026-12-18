package io.github.pgatzka.structurizer.attribute

import io.github.pgatzka.structurizer.path.PathType

data class ScalarAttribute(
    override val type: PathType,
    override val path: String,
    override val required: Boolean
) : Attribute {

    init {
        require(type.scalar) { "$type is not a scalar" }
    }

}