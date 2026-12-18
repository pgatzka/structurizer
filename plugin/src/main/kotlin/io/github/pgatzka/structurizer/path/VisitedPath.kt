package io.github.pgatzka.structurizer.path

data class VisitedPath(
    val path: String,
    val types: MutableSet<PathType> = mutableSetOf(),
    var count: Int = 0,
    val parent: VisitedPath? = null
) {

    companion object {
        val integralTypes = listOf(PathType.INTEGER, PathType.LONG, PathType.BIG_INTEGER)

        val floatingTypes = listOf(PathType.FLOAT, PathType.DOUBLE, PathType.BIG_DECIMAL)

        fun create(path: String, parent: VisitedPath? = null): VisitedPath {
            return VisitedPath(path, parent = parent)
        }
    }

    fun isRequired(): Boolean = (parent == null || count == parent.count) && PathType.NULL !in types

    fun visit(type: PathType) {
        types.add(type)
        count++
    }

    fun getType(): PathType {
        val candidates = types - PathType.NULL

        if (candidates.isEmpty()) return PathType.NULL
        if (candidates.size == 1) return candidates.first()

        if (candidates.all { it in integralTypes || it in floatingTypes }) {
            return widenNumeric(candidates)
        }

        if (candidates == setOf(PathType.OBJECT, PathType.MAP)) return PathType.MAP

        return PathType.STRING
    }

    private fun widenNumeric(numeric: Set<PathType>): PathType {
        val integral = numeric.filter { it in integralTypes }
        val floating = numeric.filter { it in floatingTypes }

        if (floating.isEmpty()) return integral.maxBy { integralTypes.indexOf(it) }
        if (integral.isEmpty()) return floating.maxBy { floatingTypes.indexOf(it) }

        val needsBigDecimal = PathType.LONG in integral ||
                PathType.BIG_INTEGER in integral ||
                PathType.BIG_DECIMAL in floating

        return if (needsBigDecimal) PathType.BIG_DECIMAL else PathType.DOUBLE
    }

}
