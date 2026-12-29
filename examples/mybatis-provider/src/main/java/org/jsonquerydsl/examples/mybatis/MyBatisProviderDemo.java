package org.jsonquerydsl.examples.mybatis;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.SelectProvider;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 演示 MyBatis 执行 SDK 生成的分组分页查询和计数查询。
 */
public final class MyBatisProviderDemo {

    private MyBatisProviderDemo() {
    }

    public static void main(String[] args) throws IOException, SQLException {
        String query = readQuery();
        try (SqlSession session = createSessionFactory().openSession()) {
            seedDatabase(session.getConnection());
            CustomerMapper mapper = session.getMapper(CustomerMapper.class);
            List<Map<String, Object>> rows = mapper.selectRows(query);
            long total = mapper.selectCount(query);
            System.out.println("Rows: " + rows);
            System.out.println("Total: " + total);
        }
    }

    static String readQuery() throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                Resources.getResourceAsStream("query.json"), StandardCharsets.UTF_8))) {
            return reader.lines().collect(Collectors.joining("\n"));
        }
    }

    static SqlSessionFactory createSessionFactory() {
        UnpooledDataSource dataSource = new UnpooledDataSource("org.h2.Driver", "jdbc:h2:mem:", "sa", "");
        Configuration configuration = new Configuration(
                new Environment("demo", new JdbcTransactionFactory(), dataSource)
        );
        configuration.addMapper(CustomerMapper.class);
        return new SqlSessionFactoryBuilder().build(configuration);
    }

    static void seedDatabase(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE customer (city VARCHAR(30), status VARCHAR(10))");
            statement.execute("INSERT INTO customer VALUES ('Beijing', 'ACTIVE'), ('Beijing', 'ACTIVE'), "
                    + "('Shanghai', 'ACTIVE'), ('Shanghai', 'ACTIVE'), ('Shanghai', 'ACTIVE'), "
                    + "('Shenzhen', 'ACTIVE'), ('Suzhou', 'INACTIVE'), ('Suzhou', 'INACTIVE')");
        }
    }

    public interface CustomerMapper {

        @SelectProvider(type = QueryPlanProvider.class, method = "selectRows")
        List<Map<String, Object>> selectRows(@Param("dsl") String dsl);

        @SelectProvider(type = QueryPlanProvider.class, method = "selectCount")
        long selectCount(@Param("dsl") String dsl);
    }
}
