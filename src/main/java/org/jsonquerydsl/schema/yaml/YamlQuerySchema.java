package org.jsonquerydsl.schema.yaml;

import org.jsonquerydsl.ast.FieldType;
import org.jsonquerydsl.error.DslAssert;
import org.jsonquerydsl.error.DslErrors;
import org.jsonquerydsl.schema.QuerySchema;
import org.jsonquerydsl.schema.RelationSchema;
import org.jsonquerydsl.schema.TableSchema;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

/**
 * 从 YAML 的 {@code tables} 和 {@code relations} 加载查询元数据。字段类型使用 {@link FieldType}。
 */
public final class YamlQuerySchema implements QuerySchema {

    private final QuerySchema delegate;

    private YamlQuerySchema(QuerySchema delegate) {
        this.delegate = delegate;
    }

    /**
     * 从 YAML 文本加载。
     */
    public static YamlQuerySchema fromYaml(String yaml) {
        DslAssert.notNull(yaml, "QuerySchema YAML text is required.");
        return new YamlQuerySchema(YamlSchemaParser.parse(yaml));
    }

    /**
     * 从 UTF-8 输入流加载。读取结束后关闭输入流。
     */
    public static YamlQuerySchema from(InputStream stream) {
        DslAssert.notNull(stream, "A QuerySchema YAML input stream is required.");
        try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return fromYaml(readText(reader));
        } catch (IOException ex) {
            throw DslErrors.yamlReadFailed(ex);
        }
    }

    /**
     * 从文件加载。
     */
    public static YamlQuerySchema fromFile(String path) {
        DslAssert.notNull(path, "A QuerySchema YAML file path is required.");
        try (InputStream stream = Files.newInputStream(Paths.get(path))) {
            return from(stream);
        } catch (IOException ex) {
            throw DslErrors.yamlReadFailed(ex);
        }
    }

    /**
     * 从类路径资源加载。资源不存在时抛出异常。
     */
    public static YamlQuerySchema fromClasspath(String resource) {
        DslAssert.notNull(resource, "A QuerySchema YAML classpath resource is required.");
        try (InputStream stream = YamlQuerySchema.class.getResourceAsStream(resource)) {
            if (stream == null) {
                throw DslErrors.schemaResourceMissing(resource);
            }
            return from(stream);
        } catch (IOException ex) {
            throw DslErrors.yamlReadFailed(ex);
        }
    }

    @Override
    public TableSchema table(String name) {
        return delegate.table(name);
    }

    @Override
    public RelationSchema relation(String id) {
        return delegate.relation(id);
    }

    private static String readText(Reader reader) throws IOException {
        char[] buffer = new char[4096];
        StringBuilder text = new StringBuilder();
        int count;
        while ((count = reader.read(buffer)) != -1) {
            text.append(buffer, 0, count);
        }
        return text.toString();
    }
}
