package com.aolo.agent.tools;

import java.util.List;

/**
 * 工具执行结果：resultForModel 喂给模型；rawResult 落库供平台端折叠查看；links 汇总为前端跳转按钮。
 */
public record ToolExecution(String resultForModel, String rawResult, List<ActionLink> links, boolean needLogin) {
}
