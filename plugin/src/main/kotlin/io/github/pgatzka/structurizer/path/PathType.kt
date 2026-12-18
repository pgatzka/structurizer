package io.github.pgatzka.structurizer.path

import com.palantir.javapoet.ClassName
import com.palantir.javapoet.TypeName
import tools.jackson.core.JsonParser
import tools.jackson.databind.JsonNode
import tools.jackson.databind.node.JsonNodeType
import java.math.BigDecimal
import java.math.BigInteger

enum class PathType(val scalar: Boolean, val typeName: TypeName? = null) {
    ARRAY(false),
    OBJECT(false),
    MAP(false),
    BOOLEAN(true, TypeName.BOOLEAN),
    STRING(true, ClassName.get(String::class.java)),
    NULL(true, ClassName.get(Any::class.java)),
    INTEGER(true, TypeName.INT),
    LONG(true, TypeName.LONG),
    BIG_INTEGER(true, ClassName.get(BigInteger::class.java)),
    FLOAT(true, TypeName.FLOAT),
    DOUBLE(true, TypeName.DOUBLE),
    BIG_DECIMAL(true, ClassName.get(BigDecimal::class.java));

    companion object {
        fun of(node: JsonNode): PathType {
            return when (node.nodeType) {
                JsonNodeType.ARRAY -> ARRAY
                JsonNodeType.OBJECT -> OBJECT
                JsonNodeType.STRING -> STRING
                JsonNodeType.BOOLEAN -> BOOLEAN
                JsonNodeType.NULL -> NULL
                JsonNodeType.NUMBER -> {
                    when (node.numberType()) {
                        JsonParser.NumberType.INT -> INTEGER
                        JsonParser.NumberType.LONG -> LONG
                        JsonParser.NumberType.BIG_INTEGER -> BIG_INTEGER
                        JsonParser.NumberType.FLOAT -> FLOAT
                        JsonParser.NumberType.DOUBLE -> DOUBLE
                        JsonParser.NumberType.BIG_DECIMAL -> classifyDecimal(node.decimalValue())
                    }
                }

                else -> TODO("Type conversion not implemented for ${node.nodeType}")
            }
        }


        private fun classifyDecimal(v: BigDecimal): PathType {
            val f = v.toFloat()
            if (f.isFinite() && BigDecimal(f.toString()).compareTo(v) == 0) return FLOAT
            val d = v.toDouble()
            if (d.isFinite() && BigDecimal(d.toString()).compareTo(v) == 0) return DOUBLE
            return BIG_DECIMAL
        }
    }


}