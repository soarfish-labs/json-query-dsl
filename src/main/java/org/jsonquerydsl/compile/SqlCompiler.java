package org.jsonquerydsl.compile;

import org.jsonquerydsl.ast.FilterNode;
import org.jsonquerydsl.ast.FilterOperator;
import org.jsonquerydsl.ast.JoinSpec;
import org.jsonquerydsl.ast.OrderSpec;
import org.jsonquerydsl.ast.PageWindow;
import org.jsonquerydsl.ast.QueryLimits;
import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.ast.QuerySpecValidator;
import org.jsonquerydsl.ast.ResultColumn;
import org.jsonquerydsl.compile.spi.ClauseContributor;
import org.jsonquerydsl.compile.spi.ColumnResolver;
import org.jsonquerydsl.compile.spi.CompileInterceptor;
import org.jsonquerydsl.compile.spi.MetricFunction;
import org.jsonquerydsl.compile.spi.MetricRegistry;
import org.jsonquerydsl.compile.spi.OperatorRenderer;
import org.jsonquerydsl.compile.spi.SqlDialect;
import org.jsonquerydsl.error.DslAssert;
import org.jsonquerydsl.error.DslErrors;
import org.jsonquerydsl.error.DslMessages;
import org.jsonquerydsl.internal.BuiltinOperator;
import org.jsonquerydsl.internal.QueryKeys;
import org.jsonquerydsl.internal.RelationConditions;
import org.jsonquerydsl.schema.FieldSchema;
import org.jsonquerydsl.schema.JoinType;
import org.jsonquerydsl.schema.QuerySchema;
import org.jsonquerydsl.schema.RelationCondition;
import org.jsonquerydsl.schema.RelationSchema;
import org.jsonquerydsl.schema.TableSchema;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.StringJoiner;
import java.util.function.Function;

/**
 * 根据调用方提供的 {@link QuerySchema}，将 {@link QuerySpec} 编译为参数化 {@link SqlPlan}。
 * 方言、指标、运算符渲染、强制条件和编译拦截均由扩展点提供。
 */
public final class SqlCompiler {

    private static final FilterOperator EQ = new FilterOperator(BuiltinOperator.EQ.symbol(), BuiltinOperator.EQ.arity());

    private final QuerySchema schema;
    private final SqlDialect dialect;
    private final SqlTableNaming tableNaming;
    private final QueryLimits limits;
    private final MetricRegistry metrics;
    private final List<OperatorRenderer> renderers;
    private final List<ClauseContributor> contributors;
    private final List<CompileInterceptor> interceptors;

    public SqlCompiler(QuerySchema schema, SqlDialect dialect, MetricRegistry metrics,
                       List<OperatorRenderer> renderers, List<ClauseContributor> contributors,
                       List<CompileInterceptor> interceptors) {
        this(schema, dialect, metrics, renderers, contributors, interceptors, SqlTableNaming.GENERATED);
    }

    public SqlCompiler(QuerySchema schema, SqlDialect dialect, MetricRegistry metrics,
                       List<OperatorRenderer> renderers, List<ClauseContributor> contributors,
                       List<CompileInterceptor> interceptors, SqlTableNaming tableNaming) {
        this(schema, dialect, metrics, renderers, contributors, interceptors, tableNaming, QueryLimits.defaults());
    }

    /**
     * 配置编译阶段使用的表命名和查询列表上限。
     */
    public SqlCompiler(QuerySchema schema, SqlDialect dialect, MetricRegistry metrics,
                       List<OperatorRenderer> renderers, List<ClauseContributor> contributors,
                       List<CompileInterceptor> interceptors, SqlTableNaming tableNaming, QueryLimits limits) {
        this.schema = schema;
        this.dialect = dialect;
        this.tableNaming = Objects.requireNonNull(tableNaming, DslMessages.TABLE_NAMING_REQUIRED);
        this.limits = Objects.requireNonNull(limits, DslMessages.QUERY_LIMITS_REQUIRED);
        this.metrics = metrics;
        this.renderers = renderers;
        this.contributors = new ArrayList<>(contributors);
        this.contributors.sort(java.util.Comparator.comparingInt(ClauseContributor::order));
        this.interceptors = new ArrayList<>(interceptors);
        this.interceptors.sort(java.util.Comparator.comparingInt(CompileInterceptor::order));
    }

    /**
     * 将查询编译为参数化计划，并在编译前后执行拦截器。
     */
    public SqlPlan compile(QuerySpec spec) {
        DslAssert.notNull(spec, DslMessages.QUERY_DEFINITION_REQUIRED);

        for (CompileInterceptor interceptor : interceptors) {
            interceptor.beforeCompile(spec);
        }

        QuerySpecValidator.validate(spec, limits);
        SqlPlan plan = doCompile(spec);

        for (int i = interceptors.size() - 1; i >= 0; i--) {
            interceptors.get(i).afterCompile(plan);
        }
        return plan;
    }

    private SqlPlan doCompile(QuerySpec spec) {
        TableSchema table = requireTable(spec.table());
        boolean aggregated = !spec.metrics().isEmpty();
        DslAssert.isTrue(aggregated || spec.groupBy().isEmpty(), DslMessages.GROUP_BY_REQUIRES_METRICS);
        DslAssert.isTrue(aggregated || spec.having() == null, DslMessages.HAVING_REQUIRES_METRICS);

        CompileContext joins = new CompileContext();
        Scope main = buildScope(table, spec.joins(), joins);
        Projections projection = buildProjections(spec, main, aggregated);
        BoundClause where = buildWhere(spec, main);
        BoundClause having = buildHaving(spec, main, projection);
        String orderBy = buildOrderBy(spec, main, projection);

        PageWindow window = spec.pageWindow();
        CompileContext paginationContext = new CompileContext();
        String paginationSql = dialect.renderPagination(window, paginationContext);

        // 数据和计数查询共用 JOIN、WHERE、HAVING 参数，只有数据查询带分页。
        List<Object> shared = new ArrayList<>(joins.params());
        shared.addAll(where.parameters);
        shared.addAll(having.parameters);
        List<Object> parameters = new ArrayList<>(shared);
        parameters.addAll(paginationContext.params());

        String fromWhere = " FROM " + main.from + where.sql;
        String groupBy = projection.groupItems.isEmpty() ? "" : " GROUP BY " + String.join(", ", projection.groupItems);
        String queryBody = fromWhere + groupBy + having.sql;
        String sql = "SELECT " + String.join(", ", projection.selectItems)
                + queryBody + orderBy + paginationSql;
        String countSql = buildCountSql(spec.countMode(), fromWhere, queryBody, projection);

        checkBudget(parameters.size());
        return new SqlPlan(
                sql,
                countSql,
                parameters,
                countSql == null ? Collections.emptyList() : shared,
                projection.columns,
                aggregated,
                window.pageNum(),
                window.pageSize(),
                window.note()
        );
    }

    private Scope buildScope(TableSchema table, List<JoinSpec> joins, CompileContext ctx) {
        String reference = mainAlias(table);
        String suggestion = tableNaming.usesBusinessAliases() ? "t0" : reference;
        String rootAlias = tableNaming.alias(table, null, suggestion);
        TableBinding root = bindTable(table, rootAlias);
        Scope scope = new Scope(root, reference);
        scope.aliasSeq = rootAliasOrdinal(rootAlias);
        ctx.tableAliasAllocator(scope::nextAlias);

        StringBuilder from = new StringBuilder(root.fromSql);
        for (JoinSpec join : joins) {
            appendJoin(from, scope, join, ctx);
        }
        scope.from = from.toString();
        return scope;
    }

    private void appendJoin(StringBuilder from, Scope scope, JoinSpec join, CompileContext ctx) {
        RelationSchema relation = requireRelation(join.relation());
        TableSchema joinedTable = requireTable(relation.toTable());
        JoinType type = resolveJoinType(join.type(), relation);
        if (!dialect.supportsJoinType(type)) {
            throw DslErrors.unsupportedJoinType(relation.id(), type.name());
        }

        String sourceRef = join.from() == null ? QueryKeys.ROOT_REFERENCE : join.from();
        String sourceKey = QueryKeys.ROOT_REFERENCE.equalsIgnoreCase(sourceRef) ? scope.reference : sourceRef;
        TableBinding source = scope.tables.get(sourceKey);
        if (source == null) {
            throw DslErrors.joinSourceNotFound(relation.id(), sourceRef);
        }
        String expectedSource = relationSourceTable(relation);
        if (!source.table.name().equals(expectedSource)) {
            throw DslErrors.joinSourceTableMismatch(relation.id(), sourceRef, source.table.name(), expectedSource);
        }

        String targetRef = join.alias();
        if (targetRef.trim().isEmpty()) {
            throw DslErrors.blankField(QueryKeys.JOINS, QueryKeys.ALIAS);
        }
        if (QueryKeys.ROOT_REFERENCE.equalsIgnoreCase(targetRef) || scope.tables.containsKey(targetRef)) {
            throw DslErrors.duplicateJoinReference(targetRef);
        }
        String targetAlias = tableNaming.alias(joinedTable, relation, scope.nextAlias());
        TableBinding target = bindTable(joinedTable, targetAlias);
        for (TableBinding visible : scope.tables.values()) {
            checkDistinctQualifier(visible, target);
        }

        from.append(' ').append(type.name()).append(" JOIN ")
                .append(target.fromSql)
                .append(" ON ")
                .append(renderRelation(relation, source, target, ctx, false));
        scope.tables.put(targetRef, target);
    }

    /**
     * JOIN 和 EXISTS 共用关系条件。保留方言要求的关联列顺序，固定值通过比较渲染器绑定。
     */
    private String renderRelation(RelationSchema relation, TableBinding source, TableBinding target,
                                  CompileContext ctx, boolean targetFirst) {
        List<RelationCondition> conditions = relation.on();
        RelationConditions.requireKey(relation.id(), conditions);
        StringJoiner predicates = new StringJoiner(" AND ");
        for (RelationCondition condition : conditions) {
            String right = qualify(target, condition.toColumn());
            if (condition.isFixed()) {
                FilterNode comparison = FilterNode.compare(condition.toColumn(), EQ, condition.value());
                predicates.add(renderCompare(comparison, right, ctx, true));
            } else {
                String left = qualify(source, condition.fromColumn());
                predicates.add(targetFirst ? right + " = " + left : left + " = " + right);
            }
        }
        return predicates.toString();
    }

    private TableBinding bindTable(TableSchema table, String alias) {
        boolean businessAliases = tableNaming.usesBusinessAliases();
        String tableSql = dialect.quoteTableName(table.name());
        String qualifier = businessAliases ? dialect.quoteTableAlias(alias) : dialect.quote(alias);
        return new TableBinding(table, qualifier, tableSql + " " + qualifier);
    }

    private static void checkDistinctQualifier(TableBinding source, TableBinding target) {
        if (source.qualifier.equalsIgnoreCase(target.qualifier)) {
            throw DslErrors.duplicateSqlTableQualifier(target.qualifier);
        }
    }

    /**
     * 读取以 {@code t} 或 {@code T} 开头的根别名序号。无法读取时返回 0。
     */
    private static int rootAliasOrdinal(String alias) {
        if (alias != null && alias.length() > 1 && (alias.charAt(0) == 't' || alias.charAt(0) == 'T')) {
            try {
                return Math.max(0, Integer.parseInt(alias.substring(1)));
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }

    private JoinType resolveJoinType(String raw, RelationSchema relation) {
        if (raw == null || raw.trim().isEmpty()) {
            return relation.defaultJoin();
        }
        try {
            return JoinType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw DslErrors.invalidJoinType(relation.id(), raw, ex);
        }
    }

    private Projections buildProjections(QuerySpec spec, Scope main, boolean aggregated) {
        Projections projection = new Projections();
        if (aggregated) {
            for (String group : spec.groupBy()) {
                Resolved resolved = resolveProjection(main, group, true);
                String ref = ref(resolved);
                projection.groupItems.add(ref);
                projection.add(ref + " AS " + dialect.quoteAlias(group),
                        fieldColumn(group, resolved.binding.table, resolved.field));
                projection.outputNames.add(group);
                projection.havingExpressions.put(group, ref);
            }

            ColumnResolver resolver = metricColumns(main);
            for (String metric : spec.metrics()) {
                MetricFunction function = metrics.resolve(metric);
                String expression = function.render(metric, resolver, dialect);
                projection.add(expression + " AS " + dialect.quoteAlias(metric),
                        new ResultColumn(metric, null, true, function.resultType(metric, resolver)));
                projection.outputNames.add(metric);
                projection.metricNames.add(metric);
                projection.havingExpressions.put(metric, expression);
            }
            return projection;
        }

        if (spec.select().isEmpty()) {
            for (FieldSchema field : main.root.table.fields()) {
                if (field.returnable()) {
                    String column = qualify(main.root, field.column());
                    if (!field.id().equals(field.column())) {
                        column += " AS " + dialect.quoteAlias(field.id());
                    }
                    projection.add(column, fieldColumn(field.id(), main.root.table, field));
                }
            }
            if (projection.selectItems.isEmpty()) {
                throw DslErrors.noReturnableFields(main.root.table.name());
            }
            return projection;
        }

        for (String select : spec.select()) {
            Resolved resolved = resolveProjection(main, select, false);
            projection.add(ref(resolved) + " AS " + dialect.quoteAlias(select),
                    fieldColumn(select, resolved.binding.table, resolved.field));
            projection.outputNames.add(select);
        }
        return projection;
    }

    /**
     * 同一查询内，指标表达式和结果类型共用字段解析结果。
     */
    private ColumnResolver metricColumns(Scope scope) {
        return new ColumnResolver() {
            private final Map<String, Resolved> fields = new LinkedHashMap<>();

            private Resolved field(String fieldId) {
                return fields.computeIfAbsent(fieldId, id -> resolve(scope, id, false));
            }

            @Override
            public String columnRef(String fieldId) {
                return ref(field(fieldId));
            }

            @Override
            public FieldSchema fieldSchema(String fieldId) {
                return field(fieldId).field;
            }
        };
    }

    private Resolved resolveProjection(Scope scope, String reference, boolean queryable) {
        Resolved resolved = resolve(scope, reference, queryable);
        if (!resolved.field.returnable()) {
            throw DslErrors.fieldNotReturnable(reference);
        }
        return resolved;
    }

    private ResultColumn fieldColumn(String reference, TableSchema table, FieldSchema field) {
        return new ResultColumn(reference, reference, false, field.type(), table.name(), field.id());
    }

    private BoundClause buildWhere(QuerySpec spec, Scope main) {
        CompileContext ctx = conditionContext(main);

        List<String> fragments = new ArrayList<>();
        Function<String, String> columnRef = id -> ref(resolve(main, id, true));
        for (ClauseContributor contributor : contributors) {
            int parameterStart = ctx.size();
            String contributed = contributor.contributeWhere(spec, main.root.table, ctx);
            if (contributed != null && !contributed.trim().isEmpty()) {
                fragments.add("(" + contributed + ")");
            } else {
                ctx.params().subList(parameterStart, ctx.size()).clear();
            }
            for (FilterNode predicate : contributor.contributePredicates(spec, main.root.table)) {
                QuerySpecValidator.validateCondition(predicate, QueryKeys.CONDITION);
                fragments.add("(" + renderFilter(predicate, columnRef, main, ctx) + ")");
            }
        }

        if (spec.where() != null) {
            String user = renderFilter(spec.where(), columnRef, main, ctx);
            if (user != null && !user.isEmpty()) {
                boolean bareExists = dialect.usesSequentialTableAliases()
                        && spec.where().kind() == FilterNode.Kind.EXISTS;
                fragments.add(bareExists ? user : "(" + user + ")");
            }
        }
        String sql = fragments.isEmpty() ? "" : " WHERE " + String.join(" AND ", fragments);
        return new BoundClause(sql, ctx.params());
    }

    private CompileContext conditionContext(Scope main) {
        CompileContext ctx = new CompileContext();
        ctx.tableAliasAllocator(main::nextAlias);
        return ctx;
    }

    private BoundClause buildHaving(QuerySpec spec, Scope main, Projections projection) {
        CompileContext ctx = conditionContext(main);
        if (spec.having() == null) {
            return new BoundClause("", ctx.params());
        }
        Function<String, String> expressionRef = id -> {
            String expression = projection.havingExpressions.get(id);
            if (expression == null) {
                throw DslErrors.invalidHavingReference(id);
            }
            return expression;
        };
        String predicate = renderFilter(spec.having(), expressionRef, main, ctx);
        if (predicate == null) {
            return new BoundClause("", ctx.params());
        }
        if (dialect.havingUsesAggregateExpression()) {
            predicate = "(" + predicate + ")";
        }
        return new BoundClause(" HAVING " + predicate, ctx.params());
    }

    private String buildOrderBy(QuerySpec spec, Scope main, Projections projection) {
        if (spec.orderBy().isEmpty()) {
            return dialect.defaultOrderBy();
        }
        List<String> items = new ArrayList<>();
        for (OrderSpec order : spec.orderBy()) {
            String field = order.field();
            String expression;
            if (projection.metricNames.contains(field)) {
                expression = dialect.havingUsesAggregateExpression()
                        ? projection.havingExpressions.get(field) : dialect.quoteAlias(field);
            } else {
                expression = ref(resolve(main, field, true));
                if (!projection.metricNames.isEmpty() && !projection.groupItems.contains(expression)) {
                    throw DslErrors.invalidAggregateOrderReference(field);
                }
                if (!dialect.orderByUsesColumnRef() && projection.outputNames.contains(field)) {
                    expression = dialect.quoteAlias(field);
                }
            }
            items.add(expression + (order.desc() ? " DESC" : " ASC"));
        }
        return " ORDER BY " + String.join(", ", items);
    }

    private String buildCountSql(String countMode, String fromWhere, String queryBody, Projections projection) {
        if (QueryKeys.COUNT_NONE.equals(countMode)) {
            return null;
        }
        String selectCount = "SELECT " + dialect.countExpression();
        if (projection.metricNames.isEmpty()) {
            return selectCount + fromWhere;
        }

        String innerProjection = dialect.countSubqueryProjection(!projection.groupItems.isEmpty());
        return selectCount + " FROM (SELECT " + innerProjection + queryBody + ") " + dialect.countAlias();
    }

    private String renderFilter(FilterNode node, Function<String, String> columnRef, Scope scope, CompileContext ctx) {
        switch (node.kind()) {
            case AND:
                return joinChildren(node, " AND ", columnRef, scope, ctx);
            case OR:
                return joinChildren(node, " OR ", columnRef, scope, ctx);
            case NOT:
                return "NOT (" + renderFilter(node.children().get(0), columnRef, scope, ctx) + ")";
            case EXISTS:
                return renderExists(node, scope, ctx);
            case COMPARE:
                return renderCompare(node, columnRef.apply(node.field()), ctx, false);
            default:
                throw DslErrors.unsupportedConditionKind(node.kind());
        }
    }

    private String joinChildren(FilterNode node, String operator, Function<String, String> columnRef,
                                Scope scope, CompileContext ctx) {
        List<String> parts = new ArrayList<>();
        for (FilterNode child : node.children()) {
            String rendered = child.kind() == FilterNode.Kind.COMPARE
                    ? renderCompare(child, columnRef.apply(child.field()), ctx, true)
                    : renderFilter(child, columnRef, scope, ctx);
            if (node.kind() == FilterNode.Kind.AND && child.kind() == FilterNode.Kind.OR) {
                rendered = "(" + rendered + ")";
            }
            parts.add(rendered);
        }
        return String.join(operator, parts);
    }

    private String renderCompare(FilterNode node, String ref, CompileContext ctx, boolean booleanChild) {
        for (OperatorRenderer renderer : renderers) {
            if (renderer.supports(node.operator())) {
                String predicate = renderer.render(ref, node, ctx);
                return booleanChild && !(renderer instanceof DefaultOperatorRenderer)
                        ? "(" + predicate + ")" : predicate;
            }
        }
        throw DslErrors.unknownOperator(node.operator().symbol());
    }

    private String renderExists(FilterNode node, Scope scope, CompileContext ctx) {
        RelationSchema relation = requireRelation(node.relation());
        TableSchema toTable = requireTable(relation.toTable());
        TableBinding source = existsSource(scope, relation);
        String suggestedAlias = ctx.nextTableAlias();
        TableBinding target = bindTable(toTable, tableNaming.alias(toTable, relation, suggestedAlias));
        checkDistinctQualifier(source, target);

        Scope inner = new Scope(target, relation.id());
        boolean sequentialStyle = dialect.usesSequentialTableAliases();
        if (sequentialStyle && tableNaming == SqlTableNaming.GENERATED) {
            inner.tables.put(suggestedAlias, target);
        }

        StringBuilder sb = new StringBuilder("EXISTS (SELECT 1 FROM ")
                .append(target.fromSql)
                .append(" WHERE ");

        sb.append(renderRelation(relation, source, target, ctx, !sequentialStyle));

        if (!node.children().isEmpty()) {
            sb.append(" AND (")
                    .append(renderFilter(node.children().get(0),
                            id -> ref(resolve(inner, id, true)), inner, ctx))
                    .append(')');
        }
        return sb.append(')').toString();
    }

    private TableBinding existsSource(Scope scope, RelationSchema relation) {
        String expected = relationSourceTable(relation);
        if (scope.root.table.name().equals(expected)) {
            return scope.root;
        }

        TableBinding source = null;
        for (TableBinding candidate : scope.tables.values()) {
            if (candidate.table.name().equals(expected)) {
                if (source != null) {
                    throw DslErrors.existsSourceAmbiguous(relation.id(), expected);
                }
                source = candidate;
            }
        }
        if (source == null) {
            throw DslErrors.existsSourceNotFound(relation.id(), expected);
        }
        return source;
    }

    private TableSchema requireTable(String name) {
        TableSchema table = schema.table(name);
        if (table == null) {
            throw DslErrors.tableNotFound(name);
        }
        return table;
    }

    private RelationSchema requireRelation(String id) {
        RelationSchema relation = schema.relation(id);
        if (relation == null) {
            throw DslErrors.relationNotFound(id);
        }
        return relation;
    }

    private String relationSourceTable(RelationSchema relation) {
        TableSchema source = schema.table(relation.fromTable());
        return source == null ? relation.fromTable() : source.name();
    }

    private Resolved resolve(Scope scope, String id, boolean queryable) {
        String reference = scope.reference;
        String fieldId = id;
        int dot = id.indexOf('.');
        if (dot > 0) {
            // 按最长的已登记表引用前缀解析。
            for (String name : scope.tables.keySet()) {
                if (name.length() > dot && id.startsWith(name + ".")) {
                    dot = name.length();
                }
            }
            reference = id.substring(0, dot);
            fieldId = id.substring(dot + 1);
        }
        TableBinding target = scope.tables.get(reference);
        FieldSchema field;
        if (target == null) {
            // 表引用未匹配时，将完整标识解析为根表字段。
            target = scope.root;
            field = target.table.field(id);
            if (field != null) {
                reference = scope.reference;
                fieldId = id;
            }
        } else {
            field = target.table.field(fieldId);
        }
        if (field == null) {
            throw DslErrors.fieldNotFound(reference, fieldId);
        }
        if (queryable && !field.queryable()) {
            throw DslErrors.fieldNotQueryable(reference, fieldId);
        }
        return new Resolved(target, field);
    }

    /**
     * 用字段所属表的 SQL 限定名生成列引用。
     */
    private String ref(Resolved resolved) {
        return qualify(resolved.binding, resolved.field.column());
    }

    private String qualify(TableBinding binding, String column) {
        return binding.qualifier + "." + dialect.quote(column);
    }

    private String mainAlias(TableSchema table) {
        String alias = table.alias();
        return alias == null || alias.trim().isEmpty() ? table.name() : alias;
    }

    private void checkBudget(int total) {
        if (total > QuerySpec.MAX_PARAMS) {
            throw DslErrors.parameterLimitExceeded(QuerySpec.MAX_PARAMS, total);
        }
    }

    /**
     * 已渲染的 SQL 子句及其绑定参数。
     */
    private static final class BoundClause {
        final String sql;
        final List<Object> parameters;

        BoundClause(String sql, List<Object> parameters) {
            this.sql = sql;
            this.parameters = parameters;
        }
    }

    /**
     * 字段解析结果保留命中的表实例和字段。
     */
    private static final class Resolved {
        final TableBinding binding;
        final FieldSchema field;

        Resolved(TableBinding binding, FieldSchema field) {
            this.binding = binding;
            this.field = field;
        }
    }

    /**
     * 表实例及其 SQL 限定名和 FROM 片段。
     */
    private static final class TableBinding {
        final TableSchema table;
        final String qualifier;
        final String fromSql;

        TableBinding(TableSchema table, String qualifier, String fromSql) {
            this.table = table;
            this.qualifier = qualifier;
            this.fromSql = fromSql;
        }
    }

    /**
     * 编译作用域，按查询引用名登记可见表。
     */
    private static final class Scope {
        final TableBinding root;
        final String reference;
        final Map<String, TableBinding> tables = new LinkedHashMap<>();
        long aliasSeq;
        String from;

        Scope(TableBinding root, String reference) {
            this.root = root;
            this.reference = reference;
            tables.put(reference, root);
        }

        /**
         * 分配下一个服务端顺序物理别名（{@code t1}、{@code t2}……）。
         */
        String nextAlias() {
            return "t" + (++aliasSeq);
        }
    }

    /**
     * 保存 SELECT 和 GROUP BY 片段、结果列，以及 HAVING 和 ORDER BY 使用的输出名与表达式。
     */
    private static final class Projections {
        final List<String> selectItems = new ArrayList<>();
        final List<String> groupItems = new ArrayList<>();
        final List<ResultColumn> columns = new ArrayList<>();
        final Set<String> resultLabels = new LinkedHashSet<>();
        final Set<String> outputNames = new LinkedHashSet<>();
        final Set<String> metricNames = new LinkedHashSet<>();
        final Map<String, String> havingExpressions = new LinkedHashMap<>();

        void add(String selectItem, ResultColumn column) {
            String label = column.name();
            if (!resultLabels.add(label.toLowerCase(Locale.ROOT))) {
                throw DslErrors.duplicateResultColumn(label);
            }
            selectItems.add(selectItem);
            columns.add(column);
        }
    }
}
