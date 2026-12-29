package org.jsonquerydsl.examples.mybatis;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.SelectProvider;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;

/**
 * 演示 MyBatis 执行 SDK 生成的分组分页查询和计数查询。
 */
public final class MyBatisProviderDemo {

    private static final String QUERY = "{\"table\":\"customer\","
            + "\"where\":{\"type\":\"compare\",\"field\":\"status\",\"op\":\"eq\",\"value\":\"ACTIVE\"},"
            + "\"groupBy\":[\"city\"],\"metrics\":[\"record_count\"],"
            + "\"having\":{\"type\":\"compare\",\"field\":\"record_count\",\"op\":\"gte\",\"value\":2},"
            + "\"orderBy\":[\"city\"],\"pageNum\":2,\"pageSize\":1}";

    private MyBatisProviderDemo() {
    }

    public static void main(String[] args) throws SQLException {
        UnpooledDataSource dataSource = new UnpooledDataSource(
                "org.h2.Driver", "jdbc:h2:mem:mybatis_provider;DB_CLOSE_DELAY=-1", "sa", ""
        );
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE customer (city VARCHAR(30), status VARCHAR(10))");
            statement.execute("INSERT INTO customer VALUES ('Beijing', 'ACTIVE'), ('Beijing', 'ACTIVE'), "
                    + "('Shanghai', 'ACTIVE'), ('Shanghai', 'ACTIVE'), ('Shanghai', 'ACTIVE'), "
                    + "('Shenzhen', 'ACTIVE'), ('Suzhou', 'INACTIVE'), ('Suzhou', 'INACTIVE')");
        }

        Configuration configuration = new Configuration(
                new Environment("demo", new JdbcTransactionFactory(), dataSource)
        );
        configuration.addMapper(CustomerMapper.class);
        SqlSessionFactory factory = new SqlSessionFactoryBuilder().build(configuration);

        try (SqlSession session = factory.openSession()) {
            CustomerMapper mapper = session.getMapper(CustomerMapper.class);
            List<Map<String, Object>> rows = mapper.selectRows(QUERY);
            long total = mapper.selectCount(QUERY);
            if (rows.size() != 1 || !"Shanghai".equals(rows.get(0).get("CITY"))
                    || !Long.valueOf(3).equals(rows.get(0).get("RECORD_COUNT")) || total != 2) {
                throw new IllegalStateException("Unexpected rows or group count.");
            }
            System.out.println("Rows: " + rows);
            System.out.println("Total: " + total);
        }
    }

    public interface CustomerMapper {

        @SelectProvider(type = QueryPlanProvider.class, method = "selectRows")
        List<Map<String, Object>> selectRows(@Param("dsl") String dsl);

        @SelectProvider(type = QueryPlanProvider.class, method = "selectCount")
        long selectCount(@Param("dsl") String dsl);
    }
}
