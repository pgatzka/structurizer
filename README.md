# Structurizer

Structurizer is a Gradle plugin that reads JSON sample files and generates
Java records that match their structure. It is built for files too large
to inspect by hand:

- The files are read as a stream, so memory use depends on how complex
  the structure is, not on how large the files are.
- Whole numbers and decimal numbers get different Java types.
- A value is only nullable in the generated code if the samples show
  that it can be null or missing.
- Objects that are used as dictionaries become `Map<String, V>` instead
  of a record with thousands of components.

> The plugin is not published yet. Version `0.1.0` will be the first
> release on the Gradle Plugin Portal.

## Requirements

- Gradle 9.9 or newer (only the latest Gradle release is supported)
- Java 17 or newer in the project that uses the generated records

## Installation

Apply the plugin together with the `java` plugin:

```kotlin
plugins {
    java
    id("io.github.pgatzka.structurizer") version "0.1.0"
}
```

The generated records use Jackson and JSpecify annotations. The plugin
does not add these dependencies; add them yourself:

```kotlin
dependencies {
    // brings jackson-annotations with it
    implementation("com.fasterxml.jackson.core:jackson-databind:2.23.1")
    implementation("org.jspecify:jspecify:1.0.1")
}
```

## Usage

Register one schema for each kind of JSON document. All files of a
schema are merged into one structure.

Kotlin DSL:

```kotlin
structurizer {
    schemas {
        register("orders") {
            sources.from("data/orders.json")
            packageName = "com.example.orders"
            rootName = "Order"
        }
    }
}
```

Groovy DSL:

```groovy
structurizer {
    schemas {
        orders {
            sources.from('data/orders.json')
            packageName = 'com.example.orders'
            rootName = 'Order'
        }
    }
}
```

Each schema gets a task named `generate<Name>Pojos`, here
`generateOrdersPojos`. The task `generatePojos` runs all of them. The
generated sources are written to
`build/generated/sources/structurizer/<name>` and are part of the `main`
source set, so `compileJava` generates them on its own.

If the root of a file is an array, the record is generated for its
elements. A file may also contain several root values one after another.

### Options

| Option | Default | Meaning |
| --- | --- | --- |
| `sources` | none, required | The JSON files to read |
| `packageName` | none, required | Package of the generated records |
| `rootName` | Schema name, capitalized | Name of the record for the root value |
| `mapPaths` | empty | Paths of objects that are always a `Map` |
| `recordPaths` | empty | Paths of objects that are always a record |
| `detectMaps` | `true` | Detect map-like objects automatically |
| `maxRecordProperties` | `64` | Above this many keys, an object with values of one kind becomes a `Map` |
| `ignoreUnknownProperties` | `false` | Add `@JsonIgnoreProperties(ignoreUnknown = true)` to every record |

## How types are chosen

| In the samples | Never null | Nullable |
| --- | --- | --- |
| Whole numbers that fit in 32 bits | `int` | `@Nullable Integer` |
| Whole numbers that fit in 64 bits | `long` | `@Nullable Long` |
| Larger whole numbers | `BigInteger` | `@Nullable BigInteger` |
| At least one decimal number, such as `1.0` or `1e3` | `double` | `@Nullable Double` |
| `true` / `false` | `boolean` | `@Nullable Boolean` |
| Strings | `String` | `@Nullable String` |
| Arrays | `List<T>` | `@Nullable List<T>` |
| Objects | a record | the record with `@Nullable` |
| Map-like objects | `Map<String, V>` | `@Nullable Map<String, V>` |
| Different kinds of value, or an array that is always empty | `Object` | `@Nullable Object` |
| Only `null` | | `@Nullable Object` |

A value is nullable if it is `null` in at least one sample, or if its key
is missing in at least one object. Every record is `@NullMarked`, so
everything without `@Nullable` is never null. Elements of lists and
values of maps are marked the same way, for example
`List<@Nullable String>`.

JSON keys are turned into camelCase names. Where the name differs from
the key, the component gets `@JsonProperty` with the original key. A name
that Java does not allow, such as `class`, gets an underscore appended.

A record is named after the key it was found under. For the elements of
an array and the values of a map the name is put into the singular, so
`items` gives `Item`, while a plain object under `address` gives
`Address`. Objects with the same components share one record. If two
different structures would get the same name, the second one is prefixed
with the name of the record that contains it, and a number is appended if
that is taken as well.

## Maps

An object becomes a `Map<String, V>` instead of a record when one of
these is true:

- Its path is listed in `mapPaths`.
- All of its keys start with a digit or are UUIDs.
- It has more than `maxRecordProperties` keys and all values are of the
  same kind.
- It has eight or more keys, all values are of the same kind, and a key
  appears on average in at most a quarter of the objects.
- It has more than 512 keys, or four times `maxRecordProperties` if that
  is more, whatever the values are.
- It never has any key; it then becomes `Map<String, Object>`.

All rules but the first and the last are a heuristic and can be wrong;
`detectMaps = false` switches them off. Each run writes a report for the
schema to `build/reports/structurizer/<name>.txt` that lists every path,
the type chosen for it and, for maps, the reason. Maps and values of
mixed kinds are also printed during the build. Copy a path from the
report to override the decision:

```kotlin
structurizer {
    schemas {
        register("orders") {
            // ...
            mapPaths.add("$.labels")
            recordPaths.add("$.items[*].dimensions")
        }
    }
}
```

In a path, `$` is the root, `.key` a key of an object, `[*]` the
elements of an array and `.*` the values of a map. A key that is not a
plain identifier is written as `['some key']`.

## Limitations

- Dates, enums and other formats inside strings are not detected; they
  stay `String`.
- Decimal numbers are always `double`; there is no `BigDecimal` option.
- Only Java records with Jackson annotations are generated, no Kotlin,
  Lombok or Gson output.
- A structure that contains itself, such as a tree node with child
  nodes, becomes one record only where the nested structures are
  identical. Otherwise each level gets its own record, and the report
  says so for these records.
- The types reflect the samples. A value that is never null in the
  samples can still be null in other data.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for how to build and test the
project, and [SECURITY.md](SECURITY.md) for reporting security problems.

## License

Structurizer is licensed under the [Apache License 2.0](LICENSE).
