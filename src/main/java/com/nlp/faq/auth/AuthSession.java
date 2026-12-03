package com.nlp.faq.auth;

/**
 * 登录态常量与判定工具，集中一处避免各控制器里散落魔法字符串。
 */
public final class AuthSession {

    /** Session 中保存登录用户名的键 */
    public static final String KEY_USER = "FAQ_LOGIN_USER";

    private AuthSession() {
    }

    public static boolean isApiRequest(String uri) {
        return uri != null && uri.startsWith("/api/");
    }

    /** 只对写操作做鉴权：读接口（检索、评测、统计）保持开放，避免影响演示 */
    public static boolean isWriteMethod(String method) {
        return "POST".equalsIgnoreCase(method)
                || "PUT".equalsIgnoreCase(method)
                || "DELETE".equalsIgnoreCase(method)
                || "PATCH".equalsIgnoreCase(method);
    }
}
