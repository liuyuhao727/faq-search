package com.nlp.faq.auth;

import com.nlp.faq.config.FaqProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * 轻量鉴权拦截器。
 *
 * <p>只做两件事：保护管理页 {@code /admin}，以及保护 {@code /api/**} 的写操作。
 * 检索、问答、评测这些读接口完全开放 —— 演示时不必先登录就能展示核心 NLP 能力，
 * 只有"改数据"才需要身份，这符合真实系统的权限划分，也不给答辩现场添麻烦。
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    private final FaqProperties properties;

    public AuthInterceptor(FaqProperties properties) {
        this.properties = properties;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (!properties.getAuth().isEnabled()) {
            return true;
        }

        String uri = request.getRequestURI();

        // 登录接口本身不能要求登录，否则永远进不去（死循环）
        if (uri.startsWith("/api/auth/") || uri.equals("/login")) {
            return true;
        }

        boolean needLogin = uri.equals("/admin")
                || uri.startsWith("/admin/")
                || (AuthSession.isApiRequest(uri) && AuthSession.isWriteMethod(request.getMethod()));

        if (!needLogin || isLoggedIn(request)) {
            return true;
        }

        reject(request, response);
        return false;
    }

    private boolean isLoggedIn(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session != null && session.getAttribute(AuthSession.KEY_USER) != null;
    }

    /**
     * 分两种方式拒绝：接口请求回 401 JSON（前端能弹提示），页面请求跳登录页并带回跳地址。
     */
    private void reject(HttpServletRequest request, HttpServletResponse response) throws Exception {
        if (AuthSession.isApiRequest(request.getRequestURI())) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"code\":401,\"message\":\"该操作需要管理员登录，请先登录\"}");
            return;
        }

        String target = request.getRequestURI();
        String query = request.getQueryString();
        if (query != null && !query.isEmpty()) {
            target = target + "?" + query;
        }
        String encoded = URLEncoder.encode(target, StandardCharsets.UTF_8);
        response.sendRedirect("/login?redirect=" + encoded);
    }
}
