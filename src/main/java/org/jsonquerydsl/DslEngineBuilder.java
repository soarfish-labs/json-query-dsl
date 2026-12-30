package org.jsonquerydsl;

import org.jsonquerydsl.ast.FilterOperator;
import org.jsonquerydsl.ast.QueryLimits;
import org.jsonquerydsl.compile.AnsiSqlDialect;
import org.jsonquerydsl.compile.DefaultOperatorRenderer;
import org.jsonquerydsl.compile.SqlCompiler;
import org.jsonquerydsl.compile.SqlTableNaming;
import org.jsonquerydsl.compile.spi.ClauseContributor;
import org.jsonquerydsl.compile.spi.CompileInterceptor;
import org.jsonquerydsl.compile.spi.MetricFunction;
import org.jsonquerydsl.compile.spi.MetricRegistry;
import org.jsonquerydsl.compile.spi.OperatorRenderer;
import org.jsonquerydsl.compile.spi.SqlDialect;
import org.jsonquerydsl.error.DslAssert;
import org.jsonquerydsl.error.DslMessages;
import org.jsonquerydsl.parse.DslParser;
import org.jsonquerydsl.parse.ParseContext;
import org.jsonquerydsl.parse.spi.DefaultScalarCoercion;
import org.jsonquerydsl.parse.spi.OperatorRegistry;
import org.jsonquerydsl.parse.spi.ParseInterceptor;
import org.jsonquerydsl.parse.spi.ScalarCoercion;
import org.jsonquerydsl.parse.spi.UnknownKeyHandler;
import org.jsonquerydsl.schema.QuerySchema;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 配置并构建 DSL 引擎。
 */
public final class DslEngineBuilder {

    private QuerySchema schema;
    private SqlDialect dialect = new AnsiSqlDialect();
    private SqlTableNaming tableNaming = SqlTableNaming.GENERATED;
    private QueryLimits queryLimits = QueryLimits.defaults();
    private final MetricRegistry metrics = MetricRegistry.withDefaults();
    private final OperatorRegistry operators = OperatorRegistry.withDefaults();
    private ScalarCoercion scalarCoercion = new DefaultScalarCoercion();
    private UnknownKeyHandler unknownKeyHandler = UnknownKeyHandler.REJECT;
    private final List<OperatorRenderer> renderers = new ArrayList<>();
    private final List<ClauseContributor> contributors = new ArrayList<>();
    private final List<CompileInterceptor> compileInterceptors = new ArrayList<>();
    private final List<ParseInterceptor> parseInterceptors = new ArrayList<>();

    /**
     * 设置必填的查询元数据来源。
     */
    public DslEngineBuilder schema(QuerySchema schema) {
        this.schema = schema;
        return this;
    }

    /**
     * 替换 SQL 方言。
     */
    public DslEngineBuilder dialect(SqlDialect dialect) {
        this.dialect = dialect;
        return this;
    }

    /**
     * 设置 SQL 编译使用的表命名方式，默认由编译器分配别名。
     */
    public DslEngineBuilder tableNaming(SqlTableNaming tableNaming) {
        this.tableNaming = Objects.requireNonNull(tableNaming, DslMessages.TABLE_NAMING_REQUIRED);
        return this;
    }

    /**
     * 设置显式选择、指标、分组和排序列表的上限。
     */
    public DslEngineBuilder queryLimits(QueryLimits limits) {
        this.queryLimits = Objects.requireNonNull(limits, DslMessages.QUERY_LIMITS_REQUIRED);
        return this;
    }

    /**
     * 注册自定义指标函数。
     */
    public DslEngineBuilder metric(MetricFunction function) {
        this.metrics.register(function);
        return this;
    }

    /**
     * 注册自定义运算符及其取值形态。
     */
    public DslEngineBuilder operator(FilterOperator operator) {
        this.operators.register(operator);
        return this;
    }

    /**
     * 注册自定义运算符渲染器。按注册顺序尝试自定义渲染器，最后尝试内置渲染器。
     */
    public DslEngineBuilder operatorRenderer(OperatorRenderer renderer) {
        this.renderers.add(renderer);
        return this;
    }

    /**
     * 注册向 WHERE 注入强制条件的贡献者。
     */
    public DslEngineBuilder clauseContributor(ClauseContributor contributor) {
        this.contributors.add(contributor);
        return this;
    }

    /**
     * 注册编译拦截器。
     */
    public DslEngineBuilder compileInterceptor(CompileInterceptor interceptor) {
        this.compileInterceptors.add(interceptor);
        return this;
    }

    /**
     * 注册解析拦截器。
     */
    public DslEngineBuilder parseInterceptor(ParseInterceptor interceptor) {
        this.parseInterceptors.add(interceptor);
        return this;
    }

    /**
     * 替换标量取值处理器。
     */
    public DslEngineBuilder scalarCoercion(ScalarCoercion coercion) {
        this.scalarCoercion = coercion;
        return this;
    }

    /**
     * 替换未知键处理策略。
     */
    public DslEngineBuilder unknownKeyHandler(UnknownKeyHandler handler) {
        this.unknownKeyHandler = handler;
        return this;
    }

    /**
     * 使用当前配置构建引擎，并独立保存运算符和指标注册项。
     */
    public DslEngine build() {
        DslAssert.state(schema != null, DslMessages.SCHEMA_REQUIRED);

        OperatorRegistry operatorSnapshot = operators.snapshot();
        MetricRegistry metricSnapshot = metrics.snapshot();
        QueryLimits limits = queryLimits;
        ParseContext parseContext = new ParseContext(
                operatorSnapshot,
                scalarCoercion,
                unknownKeyHandler,
                parseInterceptors
        );

        List<OperatorRenderer> rendererChain = new ArrayList<>(renderers);
        rendererChain.add(new DefaultOperatorRenderer());

        SqlCompiler compiler = new SqlCompiler(
                schema,
                dialect,
                metricSnapshot,
                rendererChain,
                contributors,
                compileInterceptors,
                tableNaming,
                limits
        );
        return new DslEngine(new DslParser(parseContext, limits), compiler);
    }
}
