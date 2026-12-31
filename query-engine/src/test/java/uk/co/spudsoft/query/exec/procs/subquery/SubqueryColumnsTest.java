/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package uk.co.spudsoft.query.exec.procs.subquery;

import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.junit5.VertxExtension;
import java.util.Arrays;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import uk.co.spudsoft.query.defn.ColumnType;
import uk.co.spudsoft.query.defn.Condition;
import uk.co.spudsoft.query.defn.DataType;
import uk.co.spudsoft.query.defn.Processor;
import uk.co.spudsoft.query.defn.ProcessorDynamicField;
import uk.co.spudsoft.query.defn.ProcessorGroupConcat;
import uk.co.spudsoft.query.defn.ProcessorLookup;
import uk.co.spudsoft.query.defn.ProcessorLookupField;
import uk.co.spudsoft.query.defn.ProcessorMerge;
import uk.co.spudsoft.query.defn.SourcePipeline;
import uk.co.spudsoft.query.defn.SourceStatic;
import uk.co.spudsoft.query.exec.PipelineExecutor;
import uk.co.spudsoft.query.exec.PipelineInstance;
import uk.co.spudsoft.query.exec.ReadStreamWithTypes;
import uk.co.spudsoft.query.exec.context.PipelineContext;

@ExtendWith(VertxExtension.class)
@Timeout(10)
class SubqueryColumnsTest {

  private static SourcePipeline source(List<List<Object>> rows, String... columns) {
    return SourcePipeline.builder().source(SourceStatic.builder()
            .types(Arrays.stream(columns).map(c -> ColumnType.builder().column(c).type(DataType.String).build()).toList())
            .rows(rows).build()).build();
  }

  private static Future<ReadStreamWithTypes> initialize(Vertx vertx, Processor processor) {
    PipelineContext context = new PipelineContext("main", null);
    PipelineExecutor executor = PipelineExecutor.create(null, null, null, null);
    PipelineInstance pipeline = new PipelineInstance(context, null, null, null, null, null, null, null);
    ReadStreamWithTypes input = source(List.of(), "id", "key").getSource()
            .createInstance(vertx, null, null, context, executor).initialize(executor, pipeline).await();
    return processor.createInstance(vertx, null, null, context, "join").initialize(executor, pipeline, "main", 1, input);
  }

  private static void assertMissing(Vertx vertx, Processor processor, String stream, String column) {
    Future<ReadStreamWithTypes> result = initialize(vertx, processor);
    IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> result.await());
    assertEquals("Column '" + column + "' not found in " + stream + " for processor join", error.getMessage());
  }

  @Test
  void checkBothSidesOfCompositeKeyBeforeMerging(Vertx vertx) {
    ProcessorMerge.Builder merge = ProcessorMerge.builder().input(source(List.of(), "ref", "part", "other"))
            .parentIdColumns(List.of("id", "other")).childIdColumns(List.of("ref", "part"));
    assertMissing(vertx, merge.build(), "parent", "other");
    assertMissing(vertx, merge.parentIdColumns(List.of("id", "key")).childIdColumns(List.of("ref", "key")).build(), "input", "key");
  }

  @Test
  void checkGroupConcatInputButAllowNewOutputName(Vertx vertx) {
    ProcessorGroupConcat.Builder group = ProcessorGroupConcat.builder().input(source(List.of(), "ref", "value"))
            .parentIdColumns(List.of("id")).childIdColumns(List.of("ref")).parentValueColumn("names");
    assertMissing(vertx, group.childValueColumn("missing").build(), "input", "missing");
    assertEquals(DataType.String, initialize(vertx, group.childValueColumn("value").build()).await().getTypes().get("names"));
    assertEquals(DataType.String, initialize(vertx, group.childValueColumn(null).parentValueColumn(null).build()).await().getTypes().get("value"));
  }

  @Test
  void checkLookupMapAndOnlyEnabledKeys(Vertx vertx) {
    ProcessorLookupField enabled = ProcessorLookupField.builder().keyField("key").valueField("label").build();
    ProcessorLookupField disabled = ProcessorLookupField.builder().keyField("absent").valueField("unused")
            .condition(Condition.builder().expression("false").build()).build();
    ProcessorLookup.Builder lookup = ProcessorLookup.builder().map(source(List.of(), "code", "text"))
            .lookupFields(List.of(enabled, disabled)).lookupKeyField("code").lookupValueField("text");
    initialize(vertx, lookup.build()).await();
    assertMissing(vertx, lookup.lookupValueField("label").build(), "map", "label");
    assertMissing(vertx, lookup.lookupValueField("text").lookupKeyField("id").build(), "map", "id");
    ProcessorLookupField missing = ProcessorLookupField.builder().keyField("code").valueField("label").build();
    assertMissing(vertx, lookup.lookupKeyField("code").lookupFields(List.of(missing)).build(), "parent", "code");
  }

  @Test
  void checkDynamicFieldSourcesAndFallbackColumns(Vertx vertx) {
    ProcessorDynamicField.Builder dynamic = ProcessorDynamicField.builder()
            .parentIdColumns(List.of("id")).valuesParentIdColumns(List.of("ref")).valuesFieldIdColumn("field")
            .fieldDefns(source(List.of(List.of("1", "extra", "String", "")), "id", "name", "type", "column"))
            .fieldValues(source(List.of(), "ref", "field", "text")).fieldValueColumnName("absent,text");
    assertEquals(DataType.String, initialize(vertx, dynamic.build()).await().getTypes().get("extra"));
    Future<ReadStreamWithTypes> result = initialize(vertx, dynamic.fieldValueColumnName("absent,missing").build());
    assertEquals("No value column for field 'extra' in fieldValues for processor join (tried [absent, missing])",
            assertThrows(IllegalArgumentException.class, () -> result.await()).getMessage());
    assertMissing(vertx, dynamic.fieldValueColumnName("text").valuesFieldIdColumn("unknown").build(), "fieldValues", "unknown");
    assertMissing(vertx, dynamic.valuesFieldIdColumn("field").fieldNameColumn("missing").build(), "fieldDefns", "missing");
  }

  @Test
  void checkValueColumnNamedByFieldDefinition(Vertx vertx) {
    ProcessorDynamicField.Builder dynamic = ProcessorDynamicField.builder()
            .parentIdColumns(List.of("id")).valuesParentIdColumns(List.of("ref")).valuesFieldIdColumn("field")
            .fieldDefns(source(List.of(List.of("1", "extra", "String", "price")), "id", "name", "type", "column"))
            .fieldValues(source(List.of(), "ref", "field", "text"));
    assertMissing(vertx, dynamic.fieldColumnColumn("missing").build(), "fieldDefns", "missing");
    dynamic.fieldColumnColumn("column").fieldValueColumnName("text");
    assertMissing(vertx, dynamic.build(), "fieldValues", "price");
  }
}
