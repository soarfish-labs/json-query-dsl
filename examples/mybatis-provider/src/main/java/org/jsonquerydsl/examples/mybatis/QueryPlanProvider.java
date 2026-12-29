package org.jsonquerydsl.examples.mybatis;

import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.ast.FilterNode;
import org.jsonquerydsl.ast.FilterOperator;
import org.jsonquerydsl.ast.PageWindow;
import org.jsonquerydsl.compile.AnsiSqlDialect;
import org.jsonquerydsl.compile.CompileContext;
import org.jsonquerydsl.compile.SqlPlan;
import org.jsonquerydsl.compile.spi.OperatorRenderer;
import org.jsonquerydsl.compile.spi.SqlDialect;
import org.jsonquerydsl.schema.JoinType;
import org.jsonquerydsl.schema.QuerySchema;
import org.jsonquerydsl.schema.yaml.YamlQuerySchema;

import java.util.List;
import java.util.Map;

/**
 * 为 MyBatis Provider 生成查询 SQL 和参数。
 */
public final class QueryPlanProvider {

    private static final String PARAMS = "params";
    private static final QuerySchema SCHEMA = YamlQuerySchema.fromYaml(
            "tables:\n"
                    + "  - name: customer\n"
                    + "    alias: c\n"
                    + "    fields:\n"
                    + "      - {id: city, column: city, type: STRING}\n"
                    + "      - {id: status, column: status, type: STRING}\n"
    );

    private QueryPlanProvider() {
    }

    public static String selectRows(Map<String, Object> arguments) {
        SqlPlan plan = compile(arguments);
        return publish(arguments, plan.sql(), plan.parameters());
    }

    public static String selectCount(Map<String, Object> arguments) {
        SqlPlan plan = compile(arguments);
        if (plan.countSql() == null) {
            throw new IllegalArgumentException("The query plan has no count statement.");
        }
        return publish(arguments, plan.countSql(), plan.countParameters());
    }

    private static SqlPlan compile(Map<String, Object> arguments) {
        MyBatisRendering rendering = new MyBatisRendering();
        DslEngine engine = DslEngine.builder()
                .schema(SCHEMA)
                .operatorRenderer(rendering)
                .dialect(rendering)
                .build();
        return engine.query((String) arguments.get("dsl"));
    }

    private static String publish(Map<String, Object> arguments, String sql, List<Object> parameters) {
        arguments.put(PARAMS, parameters);
        System.out.println(sql);
        System.out.println(parameters);
        return sql;
    }

    /**
     * 为同一次编译的比较条件和分页生成连续的参数索引。
     */
    private static final class MyBatisRendering implements OperatorRenderer, SqlDialect {

        private final SqlDialect dialect = new AnsiSqlDialect();
        private int nextParameterIndex;

        @Override
        public boolean supports(FilterOperator operator) {
            return true;
        }

        @Override
        public String render(String column, FilterNode node, CompileContext context) {
            switch (node.operator().symbol()) {
                case "eq":
                    return column + " = " + bind(context, node.value());
                case "gte":
                    return column + " >= " + bind(context, node.value());
                default:
                    throw new IllegalArgumentException("Unsupported demo operator: " + node.operator().symbol());
            }
        }

        @Override
        public String renderPagination(PageWindow window, CompileContext context) {
            return " LIMIT " + bind(context, window.pageSize()) + " OFFSET " + bind(context, window.offset());
        }

        private String bind(CompileContext context, Object value) {
            context.bind(value);
            return "#{" + PARAMS + "[" + nextParameterIndex++ + "]}";
        }

        @Override
        public String quote(String identifier) {
            return dialect.quote(identifier);
        }

        @Override
        public String quoteTableName(String tableName) {
            return dialect.quoteTableName(tableName);
        }

        @Override
        public String quoteTableAlias(String alias) {
            return dialect.quoteTableAlias(alias);
        }

        @Override
        public String quoteAlias(String alias) {
            return dialect.quoteAlias(alias);
        }

        @Override
        public boolean supportsJoinType(JoinType type) {
            return dialect.supportsJoinType(type);
        }

        @Override
        public String paginationClause() {
            return dialect.paginationClause();
        }

        @Override
        public String countExpression() {
            return dialect.countExpression();
        }
    }
}
