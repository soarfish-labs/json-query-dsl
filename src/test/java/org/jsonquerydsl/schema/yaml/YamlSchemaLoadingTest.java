package org.jsonquerydsl.schema.yaml;

import org.jsonquerydsl.schema.Cardinality;
import org.jsonquerydsl.schema.FieldSchema;
import org.jsonquerydsl.schema.JoinType;
import org.jsonquerydsl.schema.QuerySchema;
import org.jsonquerydsl.schema.RelationSchema;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.yaml.snakeyaml.constructor.DuplicateKeyException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("schema")
class YamlSchemaLoadingTest {

    private static final String TABLES = "tables: [{name: 客户}, {name: purchase}]\n";
    private static final String RELATION = "relations: [{id: purchases, fromTable: 客户, toTable: purchase,"
            + " fromColumn: id, toColumn: customer_id";

    @Test
    @DisplayName("Reads the UTF-8 table name and uses it as the default alias")
    void fromFile_utf8TableName_usesTableNameAsDefaultAlias(@TempDir Path directory) throws IOException {
        Path file = Files.write(directory.resolve("schema.yaml"), TABLES.getBytes(StandardCharsets.UTF_8));
        QuerySchema schema = YamlQuerySchema.fromFile(file.toString());

        assertEquals("客户", schema.table("客户").name());
        assertEquals("客户", schema.table("客户").alias());
    }

    @Test
    @DisplayName("Closes the supplied stream after loading the schema")
    void from_streamInput_closesStreamAfterLoading() {
        AtomicBoolean closed = new AtomicBoolean();
        ByteArrayInputStream stream = new ByteArrayInputStream(TABLES.getBytes(StandardCharsets.UTF_8)) {
            @Override
            public void close() {
                closed.set(true);
            }
        };

        assertEquals("purchase", YamlQuerySchema.from(stream).table("purchase").name());
        assertTrue(closed.get());
    }

    @Test
    @DisplayName("Preserves the file system exception when the YAML file is missing")
    void fromFile_missingFile_preservesNoSuchFileException(@TempDir Path directory) {
        Path missing = directory.resolve("missing.yaml");
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> YamlQuerySchema.fromFile(missing.toString()));

        assertTrue(error.getMessage().startsWith("Could not read QuerySchema YAML:"));
        assertTrue(error.getCause() instanceof NoSuchFileException);
    }

    @Test
    @DisplayName("Reports the name of a missing classpath resource")
    void fromClasspath_missingResource_reportsResourceName() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> YamlQuerySchema.fromClasspath("missing-schema.yaml"));

        assertEquals("QuerySchema YAML resource \"missing-schema.yaml\" was not found.", error.getMessage());
    }

    @Test
    @DisplayName("Defaults to a one-to-many relation and a LEFT JOIN")
    void fromYaml_relationOptionsOmitted_usesOneToManyAndLeftJoin() {
        RelationSchema relation = YamlQuerySchema.fromYaml(TABLES + RELATION + "}]\n").relation("purchases");

        assertEquals(Cardinality.ONE_TO_MANY, relation.cardinality());
        assertEquals(JoinType.LEFT, relation.defaultJoin());
    }

    @Test
    @DisplayName("Uses defaults for null optional metadata")
    void fromYaml_nullOptionalMetadata_usesDefaults() {
        QuerySchema schema = YamlQuerySchema.fromYaml(
                "tables: [{name: 客户, alias: null, fields: [{id: id, column: id, type: INTEGER,"
                        + " queryable: null, returnable: null}]}, {name: purchase, fields: null}]\n"
                        + RELATION + ", cardinality: null, defaultJoin: null}]\n");

        FieldSchema id = schema.table("客户").field("id");
        assertEquals("客户", schema.table("客户").alias());
        assertTrue(id.queryable());
        assertTrue(id.returnable());
        assertTrue(schema.table("purchase").fields().isEmpty());
        assertEquals(Cardinality.ONE_TO_MANY, schema.relation("purchases").cardinality());
        assertEquals(JoinType.LEFT, schema.relation("purchases").defaultJoin());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "[customer] | The QuerySchema YAML root must be a mapping.",
            "tables: [customer] | tables[0] requires a name.",
            "tables: [{name: \" \"}] | tables[0] requires a name.",
            "tables: [{name: customer, fields: [age]}] | Table \"customer\" requires an id for fields[0].",
            "tables: [{name: customer, fields: [{id: age}]}] | Field \"customer.age\" requires a column.",
            "tables: [{name: customer, fields: [{id: age, column: age}]}] | Field \"age\" has invalid type \"missing\".",
            "{tables: [{name: customer}], relations: [{}]} | relations[0] requires an id.",
            "{tables: [{name: customer}], relations: [{id: purchases, fromTable: customer, toTable: purchase,"
                    + " fromColumn: id}]} | Relation \"purchases\" requires toColumn."
    })
    @DisplayName("Identifies the incomplete table, field, or relation definition")
    void fromYaml_incompleteMetadata_identifiesInvalidDefinition(String yaml, String message) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> YamlQuerySchema.fromYaml(yaml));

        assertTrue(error.getMessage().startsWith(message), error::getMessage);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "{tables: [{name: customer}], relatons: []} | root contains unknown key \"relatons\".",
            "tables: [{name: customer, colums: []}] | tables[0] contains unknown key \"colums\".",
            "tables: [{name: customer, fields: [{id: id, column: id, type: INTEGER, returnble: false}]}]"
                    + " | tables[0].fields[0] contains unknown key \"returnble\".",
            "{tables: [{name: customer}], relations: [{id: purchases, from: customer}]}"
                    + " | relations[0] contains unknown key \"from\".",
            "tables: {name: customer} | tables must be a sequence.",
            "tables: [{name: customer, fields: {id: id}}] | tables[0].fields must be a sequence.",
            "{tables: [{name: customer}], relations: {id: purchases}} | relations must be a sequence.",
            "tables: [{name: true}] | tables[0].name must be a string.",
            "tables: [{name: customer, fields: [{id: id, column: id, type: INTEGER, queryable: maybe}]}]"
                    + " | tables[0].fields[0].queryable must be a boolean."
    })
    @DisplayName("Rejects unknown keys and wrong value types at their schema paths")
    void fromYaml_invalidStructure_reportsSchemaPath(String yaml, String message) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> YamlQuerySchema.fromYaml(yaml));

        assertEquals("QuerySchema YAML " + message, error.getMessage());
    }

    @Test
    @DisplayName("Rejects duplicate keys in a YAML mapping")
    void fromYaml_duplicateFieldKey_reportsDuplicateLocation() {
        String yaml = "tables:\n"
                + "  - name: customer\n"
                + "    fields:\n"
                + "      - id: id\n"
                + "        column: id\n"
                + "        type: INTEGER\n"
                + "        returnable: false\n"
                + "        returnable: true\n";
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> YamlQuerySchema.fromYaml(yaml));

        assertTrue(error.getCause() instanceof DuplicateKeyException);
        assertTrue(error.getMessage().contains("duplicate key returnable"), error::getMessage);
        assertTrue(error.getMessage().contains("line 8"), error::getMessage);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "tables: [{name: customer}, {name: customer}] | tables[1].name repeats definition \"customer\".",
            "tables: [{name: customer, fields: [{id: label, column: old_value, type: STRING},"
                    + " {id: label, column: new_value, type: STRING}]}]"
                    + " | tables[0].fields[1].id repeats definition \"label\".",
            "{tables: [{name: customer}, {name: purchase}], relations: ["
                    + "{id: purchases, fromTable: customer, toTable: purchase, fromColumn: id, toColumn: customer_id},"
                    + " {id: purchases, fromTable: customer, toTable: purchase, fromColumn: alt_id, toColumn: customer_id}]}"
                    + " | relations[1].id repeats definition \"purchases\".",
            "{tables: [{name: purchase}], relations: "
                    + "[{id: purchases, fromTable: customer, toTable: purchase, fromColumn: id, toColumn: customer_id}]}"
                    + " | relations[0].fromTable references undefined table \"customer\".",
            "{tables: [{name: customer}], relations: "
                    + "[{id: purchases, fromTable: customer, toTable: purchase, fromColumn: id, toColumn: customer_id}]}"
                    + " | relations[0].toTable references undefined table \"purchase\"."
    })
    @DisplayName("Rejects duplicate definitions and undefined relation endpoints at their schema paths")
    void fromYaml_inconsistentDefinitions_reportsSchemaPath(String yaml, String message) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> YamlQuerySchema.fromYaml(yaml));

        assertEquals("QuerySchema YAML " + message, error.getMessage());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "cardinality | many | Relation \"purchases\" has invalid cardinality \"many\".",
            "defaultJoin | cross | Relation \"purchases\" has invalid defaultJoin \"cross\"."
    })
    @DisplayName("Preserves the enum exception for an invalid relation option")
    void fromYaml_invalidRelationOption_preservesEnumException(String key, String value, String message) {
        String yaml = TABLES + RELATION + ", " + key + ": " + value + "}]\n";
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> YamlQuerySchema.fromYaml(yaml));

        assertEquals(message, error.getMessage());
        assertTrue(error.getCause() instanceof IllegalArgumentException);
    }
}
