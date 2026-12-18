package com.aolo.gateway.auth;

/**
 * 网关对请求路径的鉴权要求。
 */
public enum AuthRequirement {
    /** 公开路径/预检请求：直接放行。 */
    PUBLIC,
    /** 需要买家（member）登录态。 */
    MEMBER,
    /** 需要商家（merchant）登录态。 */
    MERCHANT,
    /** 需要平台（platform）登录态。 */
    PLATFORM,
    /** 未匹配到三端/公开前缀：保持透传（不做网关鉴权）。 */
    PASSTHROUGH,
    /** 可疑/歧义路径：直接 400 拒绝，防止路径归一化差异绕过登录校验。 */
    BAD_REQUEST
}
