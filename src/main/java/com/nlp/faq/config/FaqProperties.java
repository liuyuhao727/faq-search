package com.nlp.faq.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 可调参数集中在这里，方便做参数实验（报告里 k1 / b 的敏感性分析就靠它）。
 */
@ConfigurationProperties(prefix = "faq")
public class FaqProperties {

    /** BM25 词频饱和参数 */
    private Bm25 bm25 = new Bm25();

    /** 是否开启同义词扩展 */
    private boolean synonymEnabled = true;

    /** 首次启动是否导入内置 FAQ 语料 */
    private boolean initData = true;

    /** 管理端登录配置（只保护写操作，读接口保持开放，避免影响检索演示） */
    private Auth auth = new Auth();

    public Auth getAuth() {
        return auth;
    }

    public void setAuth(Auth auth) {
        this.auth = auth;
    }

    public Bm25 getBm25() {
        return bm25;
    }

    public void setBm25(Bm25 bm25) {
        this.bm25 = bm25;
    }

    public boolean isSynonymEnabled() {
        return synonymEnabled;
    }

    public void setSynonymEnabled(boolean synonymEnabled) {
        this.synonymEnabled = synonymEnabled;
    }

    public boolean isInitData() {
        return initData;
    }

    public void setInitData(boolean initData) {
        this.initData = initData;
    }

    public static class Bm25 {
        private float k1 = 1.2f;
        private float b = 0.75f;

        public float getK1() {
            return k1;
        }

        public void setK1(float k1) {
            this.k1 = k1;
        }

        public float getB() {
            return b;
        }

        public void setB(float b) {
            this.b = b;
        }
    }

    /**
     * 轻量登录配置。刻意不引入 Spring Security：
     * 课程演示只需要"写操作要登录"，用 Session 拦截器足够，也不会出现
     * Security 默认拦截全部请求导致的跳转 / 401 问题。
     */
    public static class Auth {
        /** 关掉之后系统回到无认证状态，便于对比演示 */
        private boolean enabled = true;
        private String username = "admin";
        private String password = "123456";

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }
    }
}
