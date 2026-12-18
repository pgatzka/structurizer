package io.github.pgatzka.structurizer.attribute

import io.github.pgatzka.structurizer.path.PathType

data class ArrayAttribute(
    override val path: String,
    override val required: Boolean,
    val item: Attribute?
) : Attribute {

    override val type: PathType get() = PathType.ARRAY

}