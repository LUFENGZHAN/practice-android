package com.practice.study.common;

/**
 * 应用级配置入口：后端地址统一在这里修改，页面不展示、不提供输入
 */
public final class AppConfig {

    /**
     * 后端服务地址（只填协议+域名/IP，不带 /api；接口完整路径 /api/app/** 在各调用处直接写全，
     * 经 Nginx 代理去掉 /api 后转发到后端 /app/**；WebSocket 固定走站点根路径 /ws）
     * 真机调试填电脑局域网 IP；模拟器可改为 http://10.0.2.2:8080（直连后端时接口需去掉 /api 前缀）
     */
//    public static final String API_BASE_URL = "http://127.0.0.1:8080";
    public static final String API_BASE_URL = "http://47.117.109.213";

    private AppConfig() {
    }
}
