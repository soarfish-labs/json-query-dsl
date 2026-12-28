package org.jsonquerydsl.parse.spi;

import org.jsonquerydsl.error.DslErrors;

import java.util.Set;

/**
 * 处理查询中的未知键。
 */
public interface UnknownKeyHandler {

    /**
     * 命中不在允许集合内的键时回调。
     */
    void onUnknownKey(String path, String key, Set<String> allowed);

    /**
     * 遇到未知键时抛出异常。
     */
    UnknownKeyHandler REJECT = (path, key, allowed) -> {
        throw DslErrors.unknownKey(path, key, allowed);
    };
}
