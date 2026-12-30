package org.jsonquerydsl.internal;

import org.jsonquerydsl.error.DslErrors;
import org.jsonquerydsl.schema.RelationCondition;

import java.util.List;

/**
 * Java 和 YAML 元数据共用的关系条件校验。
 */
public final class RelationConditions {

    private RelationConditions() {
    }

    public static boolean isFixedValue(Object value) {
        return value instanceof String || value instanceof Number || value instanceof Boolean;
    }

    /**
     * 校验整组条件并返回首个列对，供旧的单列接口使用。
     */
    public static RelationCondition requireKey(String relationPath, List<RelationCondition> on) {
        String path = KeyPath.child(relationPath, SchemaKeys.ON);
        if (on == null || on.isEmpty()) {
            throw DslErrors.relationConditionsRequired(path);
        }

        RelationCondition firstKey = null;
        for (RelationCondition condition : on) {
            if (condition == null) {
                throw DslErrors.nullRelationCondition(path);
            }
            if (firstKey == null && !condition.isFixed()) {
                firstKey = condition;
            }
        }
        if (firstKey == null) {
            throw DslErrors.relationKeyRequired(path);
        }
        return firstKey;
    }
}
