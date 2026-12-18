plugins {
    id("io.github.pgatzka.structurizer")
}

structurizer {
    samples {
        register("person") {
            sampleFile = file("samples/person.json")
            maps.addAll(
                "$.addresses"
            )
            pathNameOverrides.putAll(
                mapOf(
                    "$" to "Person",
                    "$.children.[]" to "Child",
                    "$.addresses.{}" to "Address"
                )
            )
            packageName.set("org.example")
        }
        register("traders") {
            sampleFile = file("samples/traders.json")
            pathNameOverrides.putAll(
                mapOf(
                    "$" to "Traders",
                    "$.data.{}" to "Trader",
                    "$.data.{}.levels.[]" to "TraderLevel",
                    "$.data.{}.reputationLevels.[]" to "TraderReputationLevel",
                    "$.data.{}.buyAllowed" to "TraderBuyAllowed",
                    "$.data.{}.buyProhibited" to "TraderBuyProhibited"
                )
            )
            maps.addAll(
                listOf(
                    "$.data"
                )
            )
            packageName.set("org.example")
        }
    }
}