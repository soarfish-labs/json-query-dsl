package org.jsonquerydsl.schema.yaml;

import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.ast.FieldType;
import org.jsonquerydsl.ast.ResultColumn;
import org.jsonquerydsl.compile.SqlPlan;
import org.jsonquerydsl.schema.Cardinality;
import org.jsonquerydsl.schema.JoinType;
import org.jsonquerydsl.schema.QuerySchema;
import org.jsonquerydsl.schema.RelationSchema;
import org.jsonquerydsl.schema.TableSchema;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.error.YAMLException;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.stream.Collectors;

import static org.jsonquerydsl.QuerySchemaFixture.CUSTOMER_DEFAULT_SELECT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证 {@link YamlQuerySchema} 的装载校验，以及基于 YAML 和内存元数据编译查询的等价性。
 */
@Tag("schema")
class YamlQuerySchemaRegressionTest {

    private static final String SCHEMA_RESOURCE = "customer-schema.yaml";

    private DslEngine engine;

    @BeforeEach
    void setUp() {
        QuerySchema schema = YamlQuerySchema.fromClasspath(SCHEMA_RESOURCE);
        this.engine = DslEngine.builder().schema(schema).build();
    }

    @Test
    @DisplayName("Loads field types, visibility rules, and relations from YAML")
    void fromClasspath_validSchemaResource_loadsFieldAndRelationMetadata() {
        QuerySchema schema = YamlQuerySchema.fromClasspath(SCHEMA_RESOURCE);
        TableSchema customer = schema.table("customer");
        RelationSchema purchases = schema.relation("customer_purchases");

        assertNotNull(customer);
        assertEquals("t", customer.alias());
        assertEquals(FieldType.TIMESTAMP, customer.field("createTime").type());
        assertFalse(customer.field("remark").queryable());
        assertFalse(customer.field("internalTag").returnable());
        assertNull(schema.table("missing"));
        assertNotNull(purchases);
        assertEquals("customer", purchases.fromTable());
        assertEquals("purchase", purchases.toTable());
        assertEquals("id", purchases.fromColumn());
        assertEquals("customer_id", purchases.toColumn());
        assertEquals(Cardinality.ONE_TO_MANY, purchases.cardinality());
        assertEquals(JoinType.LEFT, purchases.defaultJoin());
        assertNull(schema.relation("missing"));
    }

    @Test
    @DisplayName("Projects the requested fields using YAML metadata")
    void query_explicitSelectionFromYaml_projectsRequestedFields() {
        SqlPlan plan = engine.query("{\"table\":\"customer\",\"select\":[\"customerName\",\"age\"]}");

        assertEquals(
                "SELECT t.customer_name AS customerName, t.age AS age FROM customer t LIMIT ? OFFSET ?",
                plan.sql()
        );
        assertEquals(Arrays.asList(20, 0L), plan.parameters());
    }

    @Test
    @DisplayName("Joins tables using YAML relation metadata and qualifies the joined field")
    void query_joinDefinedInYaml_usesRelationMetadata() {
        String dsl = "{\"table\":\"customer\",\"joins\":[{\"relation\":\"customer_purchases\"}],"
                + "\"where\":{\"type\":\"compare\",\"field\":\"customer_purchases.productName\","
                + "\"op\":\"eq\",\"value\":\"Notebook\"}}";
        SqlPlan plan = engine.query(dsl);

        assertEquals(
                CUSTOMER_DEFAULT_SELECT + " LEFT JOIN purchase t1 ON t.id = t1.customer_id "
                        + "WHERE (t1.product_name = ?) LIMIT ? OFFSET ?",
                plan.sql()
        );
        assertEquals(Arrays.asList("Notebook", 20, 0L), plan.parameters());
        assertEquals(
                Arrays.asList("id", "customerName", "age", "city", "createTime", "remark"),
                plan.columns().stream().map(ResultColumn::sourceField).collect(Collectors.toList())
        );
    }

    @Test
    @DisplayName("Names a dotted root field unless the reference matches a joined table")
    void query_dottedRootField_prefersRegisteredScope() {
        YamlQuerySchema schema = YamlQuerySchema.fromYaml(
                "tables:\n"
                        + "  - name: product\n"
                        + "    alias: p\n"
                        + "    fields:\n"
                        + "      - {id: price.net, column: net_price, type: INTEGER}\n"
                        + "  - name: price\n"
                        + "    fields:\n"
                        + "      - {id: net, column: price_value, type: INTEGER}\n"
                        + "relations:\n"
                        + "  - {id: product_prices, fromTable: product, toTable: price, "
                        + "fromColumn: id, toColumn: product_id}\n"
        );
        DslEngine configuredEngine = DslEngine.builder().schema(schema).build();

        SqlPlan root = configuredEngine.query("{\"table\":\"product\",\"select\":[\"price.net\"]}");
        SqlPlan joined = configuredEngine.query("{\"table\":\"product\","
                + "\"joins\":[{\"relation\":\"product_prices\",\"alias\":\"price\"}],"
                + "\"select\":[\"price.net\",\"p.price.net\"]}");

        assertEquals("SELECT p.net_price AS \"price.net\" FROM product p LIMIT ? OFFSET ?", root.sql());
        assertEquals("SELECT t1.price_value AS \"price.net\", p.net_price AS \"p.price.net\" FROM product p "
                + "LEFT JOIN price t1 ON p.id = t1.product_id LIMIT ? OFFSET ?", joined.sql());
    }

    @Test
    @DisplayName("Filters on a non-returnable field while omitting it from the default projection")
    void query_filterOnNonReturnableField_omitsFieldFromProjection() {
        SqlPlan plan = engine.query("{\"table\":\"customer\",\"where\":{\"type\":\"compare\","
                + "\"field\":\"internalTag\",\"op\":\"eq\",\"value\":\"sample\"}}");

        assertEquals(CUSTOMER_DEFAULT_SELECT + " WHERE (t.internal_tag = ?) LIMIT ? OFFSET ?", plan.sql());
        assertEquals(Arrays.asList("sample", 20, 0L), plan.parameters());
    }

    @Test
    @DisplayName("Rejects non-returnable fields in projections and grouping")
    void query_nonReturnableProjectionOrGroupingField_rejectsField() {
        IllegalArgumentException selectError = assertThrows(
                IllegalArgumentException.class,
                () -> engine.query("{\"table\":\"customer\",\"select\":[\"internalTag\"]}")
        );
        IllegalArgumentException groupError = assertThrows(
                IllegalArgumentException.class,
                () -> engine.query("{\"table\":\"customer\",\"groupBy\":[\"internalTag\"],\"metrics\":[\"record_count\"]}")
        );

        assertEquals("Field \"internalTag\" is unavailable for projection.", selectError.getMessage());
        assertEquals(selectError.getMessage(), groupError.getMessage());
    }

    @Test
    @DisplayName("Rejects default projection when the root table has no returnable fields")
    void query_rootTableWithoutReturnableFields_rejectsDefaultProjection() {
        QuerySchema schema = YamlQuerySchema.fromYaml("tables:\n"
                + "  - name: private_sample\n"
                + "    fields:\n"
                + "      - {id: tag, column: tag, type: STRING, returnable: false}\n");
        DslEngine restricted = DslEngine.builder().schema(schema).build();

        IllegalArgumentException error = assertThrows(
                IllegalArgumentException.class, () -> restricted.query("{\"table\":\"private_sample\"}")
        );

        assertEquals("Table \"private_sample\" has no returnable fields.", error.getMessage());
    }

    @Test
    @DisplayName("Rejects filters on fields marked as non-queryable in YAML")
    void query_filterOnNonQueryableYamlField_rejectsField() {
        String dsl = "{\"table\":\"customer\",\"where\":{\"type\":\"compare\","
                + "\"field\":\"remark\",\"op\":\"eq\",\"value\":\"x\"}}";
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> engine.query(dsl));
        assertEquals("Field \"t.remark\" is unavailable for filtering, grouping, or sorting.", ex.getMessage());
    }

    @Test
    @DisplayName("Requires a non-empty tables section in the YAML schema")
    void fromYaml_schemaWithoutTables_reportsRequiredTables() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> YamlQuerySchema.fromYaml("relations: []\n")
        );
        assertEquals("QuerySchema YAML requires a non-empty tables section.", ex.getMessage());
    }

    @Test
    @DisplayName("Reports an unsupported field type and preserves the enum exception")
    void fromYaml_unknownFieldType_reportsInvalidType() {
        String yaml = "tables:\n"
                + "  - name: t1\n"
                + "    fields:\n"
                + "      - {id: c, column: c, type: MONEY}\n";
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> YamlQuerySchema.fromYaml(yaml)
        );
        assertTrue(ex.getMessage().startsWith("Field \"c\" has invalid type \"MONEY\"."));
        assertTrue(ex.getCause() instanceof IllegalArgumentException);
    }

    @Test
    @DisplayName("Preserves the YAML exception when the schema syntax is malformed")
    void fromYaml_malformedSyntax_preservesYamlException() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> YamlQuerySchema.fromYaml("tables:\n\t- {id: x")
        );
        assertTrue(ex.getMessage().startsWith("Could not parse QuerySchema YAML:"));
        assertTrue(ex.getCause() instanceof YAMLException);
    }

    @Test
    @DisplayName("Rejects schema documents with custom YAML tags")
    void fromYaml_customTag_rejectsSchema() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> YamlQuerySchema.fromYaml("tables:\n  - name: !custom customer\n")
        );

        assertTrue(ex.getMessage().startsWith("Could not parse QuerySchema YAML:"));
        assertTrue(ex.getCause() instanceof YAMLException);
    }

    @Test
    @DisplayName("Preserves the original exception when reading the YAML stream fails")
    void from_streamReadFailure_preservesIOException() {
        IOException cause = new IOException("Example read failure");
        InputStream stream = new InputStream() {
            @Override
            public int read() throws IOException {
                throw cause;
            }
        };

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> YamlQuerySchema.from(stream));

        assertTrue(ex.getMessage().startsWith("Could not read QuerySchema YAML:"));
        assertSame(cause, ex.getCause());
    }
}
