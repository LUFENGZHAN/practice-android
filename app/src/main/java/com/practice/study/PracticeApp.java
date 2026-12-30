package com.practice.study;

import android.app.Application;

import com.practice.study.network.NetworkMonitor;

/**
 * 应用全局入口：负责进程级基础设施初始化
 */
public class PracticeApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        // 全局网络监控：断网清理 WebSocket 重连，网络恢复 / 切网后立即重建连接
        NetworkMonitor.get().init(this);
    }
}
