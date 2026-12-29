package org.jsonquerydsl.examples.springboot;

import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.schema.yaml.YamlQuerySchema;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/**
 * 启动本地查询服务，从类路径加载服务端定义的查询字段。
 */
@SpringBootApplication
public class QueryApplication {

    public static void main(String[] args) {
        SpringApplication.run(QueryApplication.class, args);
    }

    @Bean
    DslEngine dslEngine() {
        return DslEngine.builder()
                .schema(YamlQuerySchema.fromClasspath("/query-schema.yml"))
                .build();
    }
}
