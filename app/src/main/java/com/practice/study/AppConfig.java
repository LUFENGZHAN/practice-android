package com.practice.study;

/**
 * 应用级配置入口：后端地址统一在这里修改，页面不展示、不提供输入
 */
public final class AppConfig {

    /** 后端服务地址（真机调试填电脑局域网 IP；模拟器可改为 http://10.0.2.2:8080） */
//    public static final String API_BASE_URL = "http://127.0.0.1:8080";
    public static final String API_BASE_URL = "http://47.117.109.213:8080";

    private AppConfig() {
    }
}
