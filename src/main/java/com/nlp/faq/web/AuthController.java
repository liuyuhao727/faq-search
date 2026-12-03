package com.nlp.faq.web;

import com.nlp.faq.auth.AuthSession;
import com.nlp.faq.config.FaqProperties;
import com.nlp.faq.dto.LoginRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 登录 / 登出 / 状态查询。账号密码来自 application.yml 的 faq.auth。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final FaqProperties properties;

    public AuthController(FaqProperties properties) {
        this.properties = properties;
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@RequestBody(required = false) LoginRequest request,
                                                     HttpSession session) {
        FaqProperties.Auth auth = properties.getAuth();
        Map<String, Object> body = new LinkedHashMap<>();

        if (!auth.isEnabled()) {
            body.put("ok", true);
            body.put("message", "当前已关闭登录校验，可直接使用管理功能");
            body.put("redirect", safeRedirect(request == null ? null : request.redirect()));
            return ResponseEntity.ok(body);
        }

        String username = request == null ? null : request.username();
        String password = request == null ? null : request.password();

        if (isBlank(username) || isBlank(password)) {
            body.put("ok", false);
            body.put("message", "账号和密码都不能为空");
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
        }

        // 用常量时间比较，避免“通过响应耗时猜密码”这类问题
        boolean userOk = constantTimeEquals(username.trim(), auth.getUsername());
        boolean passOk = constantTimeEquals(password, auth.getPassword());
        if (!userOk || !passOk) {
            body.put("ok", false);
            body.put("message", "账号或密码不正确");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(body);
        }

        session.setAttribute(AuthSession.KEY_USER, auth.getUsername());
        body.put("ok", true);
        body.put("user", auth.getUsername());
        body.put("redirect", safeRedirect(request.redirect()));
        return ResponseEntity.ok(body);
    }

    @PostMapping("/logout")
    public Map<String, Object> logout(HttpSession session) {
        session.removeAttribute(AuthSession.KEY_USER);
        return Map.of("ok", true);
    }

    @GetMapping("/status")
    public Map<String, Object> status(HttpSession session) {
        Object user = session.getAttribute(AuthSession.KEY_USER);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("authEnabled", properties.getAuth().isEnabled());
        body.put("loggedIn", user != null);
        body.put("user", user == null ? "" : user.toString());
        return body;
    }

    /** 只允许跳回站内路径，防止被构造成外部跳转 */
    private String safeRedirect(String redirect) {
        if (isBlank(redirect) || !redirect.startsWith("/") || redirect.startsWith("//")) {
            return "/admin";
        }
        return redirect;
    }

    private boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8));
    }

    private boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
