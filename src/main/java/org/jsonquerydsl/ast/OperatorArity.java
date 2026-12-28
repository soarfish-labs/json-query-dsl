package org.jsonquerydsl.ast;

/**
 * 运算符的取值形态。支持单值、列表或无取值。
 */
public enum OperatorArity {
    SCALAR,
    LIST,
    NONE
}
