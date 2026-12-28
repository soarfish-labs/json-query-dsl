package org.jsonquerydsl.parse.spi;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 将 JSON 标量节点转换为 Java 值。
 */
public interface ScalarCoercion {

    /**
     * 返回用于参数绑定的 Java 值。{@code path} 标明节点位置。
     */
    Object coerce(JsonNode node, String path);
}
