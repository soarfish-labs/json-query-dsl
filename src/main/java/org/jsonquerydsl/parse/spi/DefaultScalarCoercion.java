package org.jsonquerydsl.parse.spi;

import com.fasterxml.jackson.databind.JsonNode;
import org.jsonquerydsl.error.DslErrors;

/**
 * 接受字符串和数字。整数按范围转换为 {@code Integer}、{@code Long} 或 {@code BigInteger}，小数转换为 {@code BigDecimal}。
 */
public final class DefaultScalarCoercion implements ScalarCoercion {

    @Override
    public Object coerce(JsonNode node, String path) {
        if (node == null || node.isNull()) {
            throw DslErrors.nullScalar(path);
        }
        if (node.isTextual()) {
            return node.textValue();
        }
        if (node.isIntegralNumber()) {
            if (node.canConvertToInt()) {
                return Integer.valueOf(node.intValue());
            }
            if (node.canConvertToLong()) {
                return Long.valueOf(node.longValue());
            }
            return node.bigIntegerValue();
        }
        if (node.isNumber()) {
            return node.decimalValue();
        }
        throw DslErrors.invalidScalarType(path, node);
    }
}
