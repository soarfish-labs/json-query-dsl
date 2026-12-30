package org.jsonquerydsl.internal;

/**
 * 按字段名和数组下标构造查询或元数据的校验路径。
 */
public final class KeyPath {

    private KeyPath() {
    }

    public static String child(String path, String key) {
        return path + "." + key;
    }

    public static String index(String path, int index) {
        return path + "[" + index + "]";
    }
}
