package org.jsonquerydsl.internal;

import org.jsonquerydsl.error.DslErrors;
import org.jsonquerydsl.schema.RelationCondition;

import java.util.List;

/**
 * 校验关系条件，确保 JOIN 和 EXISTS 至少通过一对列关联两张表。
 */
public final class RelationConditions {

    private RelationConditions() {
    }

    /**
     * 校验整组条件并返回首个列对，供旧的单列接口使用。
     */
    public static RelationCondition requireKey(String path, List<RelationCondition> on) {
        if (on == null || on.isEmpty()) {
            throw DslErrors.invalidRelationCondition(path, "Expected a non-empty list.");
        }

        RelationCondition firstKey = null;
        for (RelationCondition condition : on) {
            if (condition == null) {
                throw DslErrors.invalidRelationCondition(path, "Conditions cannot be null.");
            }
            if (firstKey == null && !condition.isFixed()) {
                firstKey = condition;
            }
        }
        if (firstKey == null) {
            throw DslErrors.invalidRelationCondition(path, "At least one column pair is required.");
        }
        return firstKey;
    }
}
