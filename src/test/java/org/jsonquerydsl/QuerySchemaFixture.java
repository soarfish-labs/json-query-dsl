package org.jsonquerydsl;

import org.jsonquerydsl.ast.FieldType;
import org.jsonquerydsl.schema.Cardinality;
import org.jsonquerydsl.schema.JoinType;
import org.jsonquerydsl.schema.QuerySchema;
import org.jsonquerydsl.schema.RelationSchema;
import org.jsonquerydsl.schema.TableSchema;
import org.jsonquerydsl.schema.memory.InMemoryFieldSchema;
import org.jsonquerydsl.schema.memory.InMemoryQuerySchema;
import org.jsonquerydsl.schema.memory.InMemoryRelationSchema;
import org.jsonquerydsl.schema.memory.InMemoryTableSchema;

import java.util.Arrays;

/**
 * 提供包含客户、购买记录和关联关系的内存测试元数据。
 */
public final class QuerySchemaFixture {

    public static final String CUSTOMER = "customer";
    public static final String RELATION = "customer_purchases";
    public static final String PURCHASE_CUSTOMER = "purchase.customer";
    public static final String CUSTOMER_DEFAULT_SELECT =
            "SELECT t.id, t.customer_name AS customerName, t.age, t.city, t.create_time AS createTime, "
                    + "t.remark FROM customer t";
    private static final String PURCHASE = "purchase";

    private QuerySchemaFixture() {
    }

    /**
     * 构建主表别名为 t、默认使用左连接的样例元数据。
     */
    public static QuerySchema build() {
        return build("t", JoinType.LEFT);
    }

    /**
     * 用指定的主表别名与默认连接类型构建样例元数据。
     */
    public static QuerySchema build(String customerAlias, JoinType defaultJoin) {
        TableSchema customer = new InMemoryTableSchema(
                CUSTOMER,
                customerAlias,
                Arrays.asList(
                        field("id", "id", FieldType.INTEGER),
                        field("customerName", "customer_name", FieldType.STRING),
                        field("age", "age", FieldType.INTEGER),
                        field("city", "city", FieldType.STRING),
                        field("createTime", "create_time", FieldType.TIMESTAMP),
                        new InMemoryFieldSchema("remark", "remark", FieldType.STRING, false, true)
                )
        );

        TableSchema purchase = new InMemoryTableSchema(
                PURCHASE,
                "p",
                Arrays.asList(
                        field("id", "id", FieldType.INTEGER),
                        field("customerId", "customer_id", FieldType.STRING),
                        field("productName", "product_name", FieldType.STRING),
                        field("amount", "amount", FieldType.DECIMAL)
                )
        );

        RelationSchema relation = new InMemoryRelationSchema(
                RELATION, CUSTOMER, PURCHASE, "id", "customer_id",
                Cardinality.ONE_TO_MANY, defaultJoin
        );

        RelationSchema purchaseCustomer = new InMemoryRelationSchema(
                PURCHASE_CUSTOMER, PURCHASE, CUSTOMER, "customer_id", "id",
                Cardinality.MANY_TO_ONE, JoinType.LEFT
        );
        return new InMemoryQuerySchema(Arrays.asList(customer, purchase), Arrays.asList(relation, purchaseCustomer));
    }

    private static InMemoryFieldSchema field(String id, String column, FieldType type) {
        return new InMemoryFieldSchema(id, column, type, true, true);
    }
}
