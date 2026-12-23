package io.github.pgatzka.structurizer.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.pgatzka.structurizer.internal.TypeResolver.Component;
import io.github.pgatzka.structurizer.internal.TypeResolver.RecordModel;
import io.github.pgatzka.structurizer.internal.TypeResolver.Result;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class InferenceTest {

  private static final InferenceOptions DEFAULTS =
      new InferenceOptions("Root", Set.of(), Set.of(), true, 64);

  private static Result infer(InferenceOptions options, String... documents) {
    ShapeReader reader = new ShapeReader(options);
    try {
      for (String document : documents) {
        reader.read(document);
      }
    } catch (IOException e) {
      throw new AssertionError(e);
    }
    return TypeResolver.resolve(reader, options);
  }

  private static Result infer(String... documents) {
    return infer(DEFAULTS, documents);
  }

  private static RecordModel record(Result result, String name) {
    return result.records().stream()
        .filter(r -> r.name().equals(name))
        .findFirst()
        .orElseThrow(() -> new AssertionError("no record " + name + " in " + names(result)));
  }

  private static String type(Result result, String record, String jsonName) {
    return record(result, record).components().stream()
        .filter(c -> c.jsonName().equals(jsonName))
        .map(Component::type)
        .findFirst()
        .orElseThrow(() -> new AssertionError("no component " + jsonName));
  }

  private static List<String> names(Result result) {
    return result.records().stream().map(RecordModel::name).sorted().toList();
  }

  private static List<String> javaNames(Result result, String record) {
    return record(result, record).components().stream().map(Component::javaName).toList();
  }

  @Test
  void integralNumbersGetTheSmallestTypeThatFits() {
    Result r =
        infer(
            "{\"a\":1,\"min\":-2147483648,\"max\":2147483647,\"b\":2147483648,"
                + "\"c\":123456789012345678901234567890}");
    assertEquals("int", type(r, "Root", "a"));
    assertEquals("int", type(r, "Root", "min"));
    assertEquals("int", type(r, "Root", "max"));
    assertEquals("long", type(r, "Root", "b"));
    assertEquals("BigInteger", type(r, "Root", "c"));
  }

  @Test
  void floatingPointIsKeptApartFromIntegral() {
    Result r =
        infer(
            "{\"a\":1.5,\"b\":1.0,\"c\":1e3,\"d\":1,\"e\":7}",
            "{\"a\":2,\"b\":2.0,\"c\":1,\"d\":2.5,\"e\":8}");
    assertEquals("double", type(r, "Root", "a"));
    assertEquals("double", type(r, "Root", "b"));
    assertEquals("double", type(r, "Root", "c"));
    assertEquals("double", type(r, "Root", "d"));
    assertEquals("int", type(r, "Root", "e"));
  }

  @Test
  void nullAndMissingKeysMakeAValueNullable() {
    Result r =
        infer(
            "[{\"a\":1,\"b\":\"x\",\"c\":null,\"d\":1,\"e\":true,\"f\":1.5,\"g\":[1,null],\"h\":9000000000},"
                + "{\"a\":2,\"d\":null,\"e\":null,\"f\":null,\"g\":[],\"h\":null}]");
    assertEquals("int", type(r, "Root", "a"));
    assertEquals("@Nullable String", type(r, "Root", "b"));
    assertEquals("@Nullable Object", type(r, "Root", "c"));
    assertEquals("@Nullable Integer", type(r, "Root", "d"));
    assertEquals("@Nullable Boolean", type(r, "Root", "e"));
    assertEquals("@Nullable Double", type(r, "Root", "f"));
    assertEquals("List<@Nullable Integer>", type(r, "Root", "g"));
    assertEquals("@Nullable Long", type(r, "Root", "h"));
  }

  @Test
  void neverNullScalarsArePrimitive() {
    Result r = infer("{\"b\":true,\"s\":\"x\",\"l\":[true]}");
    assertEquals("boolean", type(r, "Root", "b"));
    assertEquals("String", type(r, "Root", "s"));
    assertEquals("List<Boolean>", type(r, "Root", "l"));
  }

  @Test
  void objectsWithDataLikeKeysAreMaps() {
    Result r =
        infer(
            "{\"stock\":{\"1001\":5,\"1002\":7},"
                + "\"users\":{\"3f2b8c1e-6f0a-4b7e-9d53-0a1b2c3d4e5f\":{\"name\":\"a\"}},"
                + "\"days\":{\"2024-01-01\":1.5,\"2024-01-02\":null}}");
    assertEquals("Map<String, Integer>", type(r, "Root", "stock"));
    assertEquals("Map<String, User>", type(r, "Root", "users"));
    assertEquals("Map<String, @Nullable Double>", type(r, "Root", "days"));
    assertEquals("String", type(r, "User", "name"));
    assertTrue(
        r.notes().stream().anyMatch(n -> n.startsWith("$.stock : Map<String, Integer> (map: ")),
        r.notes().toString());
  }

  @Test
  void manyKeysOfOneKindAreAMapButMixedKindsStayARecord() {
    InferenceOptions options = new InferenceOptions("Root", Set.of(), Set.of(), true, 3);
    Result r =
        infer(
            options,
            "{\"m\":{\"a\":1,\"b\":2,\"c\":3,\"d\":4},\"n\":{\"a\":1,\"b\":\"x\",\"c\":3,\"d\":4}}");
    assertEquals("Map<String, Integer>", type(r, "Root", "m"));
    assertEquals("N", type(r, "Root", "n"));
    assertEquals(4, record(r, "N").components().size());
  }

  @Test
  void sparseKeysOfOneKindAreAMap() {
    String items =
        IntStream.range(0, 10)
            .mapToObj(i -> "{\"labels\":{\"k" + i + "\":\"v\"},\"props\":{\"a\":1,\"b\":2}}")
            .collect(Collectors.joining(",", "[", "]"));
    Result r = infer(items);
    assertEquals("Map<String, String>", type(r, "Root", "labels"));
    assertEquals("Props", type(r, "Root", "props"));
  }

  @Test
  void veryManyKeysAreCollapsedWhileReading() {
    String big =
        IntStream.range(0, 100_000)
            .mapToObj(i -> "\"key" + i + "\":{\"n\":" + i + "}")
            .collect(Collectors.joining(",", "{\"byKey\":{", "}}"));
    Result r = infer(big);
    assertEquals("Map<String, ByKey>", type(r, "Root", "byKey"));
    assertEquals("int", type(r, "ByKey", "n"));
    assertEquals(List.of("ByKey", "Root"), names(r));
  }

  @Test
  void mapPathsAndRecordPathsOverrideTheHeuristic() {
    String json = "{\"labels\":{\"en\":\"x\",\"de\":\"y\"},\"stock\":{\"1001\":5}}";
    assertEquals("Labels", type(infer(json), "Root", "labels"));

    InferenceOptions options =
        new InferenceOptions("Root", Set.of("$.labels"), Set.of("$.stock"), true, 64);
    Result r = infer(options, json);
    assertEquals("Map<String, String>", type(r, "Root", "labels"));
    assertEquals("Stock", type(r, "Root", "stock"));
    assertEquals(List.of("_1001"), javaNames(r, "Stock"));
  }

  @Test
  void detectionCanBeSwitchedOff() {
    InferenceOptions options = new InferenceOptions("Root", Set.of(), Set.of(), false, 64);
    Result r = infer(options, "{\"stock\":{\"1001\":5}}");
    assertEquals("Stock", type(r, "Root", "stock"));
  }

  @Test
  void mapPathBelowADetectedMapIsMatchedOnItsFinalPath() {
    String json = "{\"byId\":{\"1\":{\"attrs\":{\"en\":\"x\"}},\"2\":{\"attrs\":{\"de\":\"y\"}}}}";
    InferenceOptions options =
        new InferenceOptions("Root", Set.of("$.byId.*.attrs"), Set.of(), true, 64);
    Result r = infer(options, json);
    assertEquals("Map<String, ById>", type(r, "Root", "byId"));
    assertEquals("Map<String, String>", type(r, "ById", "attrs"));
    assertTrue(
        r.report().contains("$.byId.*.attrs : Map<String, String> (map: listed in mapPaths)"),
        r.report().toString());
  }

  @Test
  void keysBecomeValidJavaNames() {
    Result r =
        infer(
            "{\"first-name\":1,\"class\":1,\"ID\":1,\"user_id\":1,\"2nd\":1,\"hashCode\":1,"
                + "\"a-b\":1,\"aB\":1,\"\":1,\"UserName\":1,\"@type\":1}");
    assertEquals(
        List.of(
            "firstName",
            "class_",
            "id",
            "userId",
            "_2nd",
            "hashCode_",
            "aB",
            "aB2",
            "value",
            "userName",
            "type"),
        javaNames(r, "Root"));
  }

  @Test
  void arrayElementsGetASingularName() {
    Result r =
        infer(
            "{\"items\":[{\"a\":1}],\"categories\":[{\"b\":1}],\"boxes\":[{\"c\":1}],\"status\":{\"d\":1}}");
    assertEquals("List<Item>", type(r, "Root", "items"));
    assertEquals("List<Category>", type(r, "Root", "categories"));
    assertEquals("List<Box>", type(r, "Root", "boxes"));
    assertEquals("Status", type(r, "Root", "status"));
  }

  @Test
  void identicalShapesShareOneRecord() {
    Result r =
        infer(
            "{\"billing\":{\"address\":{\"street\":\"x\"}},\"shipping\":{\"address\":{\"street\":\"y\"}}}");
    assertEquals(List.of("Address", "Billing", "Root", "Shipping"), names(r));
  }

  @Test
  void differentShapesWithTheSameNameGetTheOwnerAsPrefix() {
    Result r =
        infer(
            "{\"billing\":{\"address\":{\"street\":\"x\"}},\"shipping\":{\"address\":{\"zip\":1}},"
                + "\"pickup\":{\"address\":{\"code\":true}}}");
    assertEquals("Address", type(r, "Billing", "address"));
    assertEquals("ShippingAddress", type(r, "Shipping", "address"));
    assertEquals("PickupAddress", type(r, "Pickup", "address"));
  }

  @Test
  void recordNamesAreUniqueIgnoringCaseAndAvoidTheRootAndJavaTypes() {
    Result r =
        infer("{\"item\":{\"a\":1},\"ITEM\":{\"b\":1},\"root\":{\"c\":1},\"string\":{\"d\":1}}");
    List<String> lower = names(r).stream().map(n -> n.toLowerCase(Locale.ROOT)).toList();
    assertEquals(lower.size(), Set.copyOf(lower).size(), names(r).toString());
    assertEquals("RootRoot", type(r, "Root", "root"));
    assertEquals("StringData", type(r, "Root", "string"));
  }

  @Test
  void severalDocumentsAreMerged() {
    Result r = infer("{\"a\":1,\"b\":\"x\"}", "{\"a\":3000000000,\"c\":true}");
    assertEquals("long", type(r, "Root", "a"));
    assertEquals("@Nullable String", type(r, "Root", "b"));
    assertEquals("@Nullable Boolean", type(r, "Root", "c"));
  }

  @Test
  void concatenatedRootValuesAreMerged() {
    Result r = infer("{\"a\":1}\n{\"a\":2,\"b\":1}\n");
    assertEquals("int", type(r, "Root", "a"));
    assertEquals("@Nullable Integer", type(r, "Root", "b"));
  }

  @Test
  void edgeCases() {
    Result r =
        infer(
            "{\"empty\":[],\"object\":{},\"mixed\":[1,\"a\"],\"either\":1,\"nested\":[[1.5]]}",
            "{\"empty\":[],\"object\":{},\"mixed\":[],\"either\":{\"x\":1},\"nested\":[]}");
    assertEquals("List<Object>", type(r, "Root", "empty"));
    assertEquals("Map<String, Object>", type(r, "Root", "object"));
    assertEquals("List<Object>", type(r, "Root", "mixed"));
    assertEquals("Object", type(r, "Root", "either"));
    assertEquals("List<List<Double>>", type(r, "Root", "nested"));
    assertTrue(
        r.notes().contains("$.either : Object (mixed: number, object)"), r.notes().toString());
  }

  @Test
  void rootArrayGeneratesTheRecordOfItsElements() {
    Result r = infer("[{\"a\":1},{\"a\":2}]");
    assertEquals("List<Root>", r.rootType());
    assertEquals(List.of("Root"), names(r));
  }

  @Test
  void rootMapGeneratesTheRecordOfItsValues() {
    Result r = infer("{\"1\":{\"a\":1},\"2\":{\"a\":2}}");
    assertEquals("Map<String, Root>", r.rootType());
    assertEquals(List.of("Root"), names(r));
  }

  @Test
  void scalarRootGeneratesNothing() {
    Result r = infer("42");
    assertEquals("Integer", r.rootType());
    assertTrue(r.records().isEmpty());
  }

  @Test
  void tooManyPropertiesForARecordIsAClearError() {
    String json =
        IntStream.range(0, 256)
            .mapToObj(i -> "\"p" + i + "\":" + i)
            .collect(Collectors.joining(",", "{\"wide\":{", "}}"));
    InferenceOptions options = new InferenceOptions("Root", Set.of(), Set.of("$.wide"), true, 64);
    IllegalStateException e = assertThrows(IllegalStateException.class, () -> infer(options, json));
    assertTrue(String.valueOf(e.getMessage()).contains("$.wide"), e.getMessage());
    assertTrue(String.valueOf(e.getMessage()).contains("mapPaths"), e.getMessage());
  }

  @Test
  void reportListsEveryPath() {
    Result r = infer("{\"id\":1,\"items\":[{\"sku\":\"a\"},{}]}");
    assertEquals(
        List.of(
            "$ : Root (record)",
            "$.id : int",
            "$.items : List<Item>",
            "$.items[*] : Item (record)",
            "$.items[*].sku : @Nullable String (key not always present)"),
        r.report());
  }

  @Test
  void reportSaysWhenRecordsComeFromARecursiveStructure() {
    Result r =
        infer(
            "{\"name\":\"a\",\"nodes\":[{\"name\":\"b\",\"nodes\":"
                + "[{\"name\":\"c\",\"nodes\":[]}]}]}");
    assertEquals(List.of("Node", "Root", "RootNode"), names(r));
    assertEquals(
        List.of(
            "$.nodes[*] : RootNode (record: nested in itself with a different shape at each"
                + " level, so each level gets its own record)"),
        r.notes());
    assertTrue(r.report().contains("$.nodes[*].nodes[*] : Node (record)"), r.report().toString());
  }
}
