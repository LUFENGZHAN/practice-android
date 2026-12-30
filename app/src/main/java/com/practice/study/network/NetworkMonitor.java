package com.practice.study.network;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;

import androidx.annotation.NonNull;

/**
 * 全局网络监控：在 Application 启动时注册系统默认网络回调。
 * 断网时通知 {@link KickSocketManager} 清理连接并停止无效重试；
 * 网络恢复 / Wi-Fi 与蜂窝切换后立即重建 WebSocket 长连接。
 */
public final class NetworkMonitor {

    private static NetworkMonitor instance;
    private ConnectivityManager.NetworkCallback callback;

    private NetworkMonitor() {
    }

    public static synchronized NetworkMonitor get() {
        if (instance == null) {
            instance = new NetworkMonitor();
        }
        return instance;
    }

    /** 注册默认网络监听：在 Application.onCreate 中调用一次，重复调用无副作用 */
    public synchronized void init(Context context) {
        if (callback != null) {
            return;
        }
        Context appContext = context.getApplicationContext();
        ConnectivityManager cm = (ConnectivityManager) appContext.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) {
            return;
        }
        ConnectivityManager.NetworkCallback networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(@NonNull Network network) {
                KickSocketManager.get().onNetworkAvailable();
            }

            @Override
            public void onLost(@NonNull Network network) {
                KickSocketManager.get().onNetworkLost();
            }
        };
        try {
            cm.registerDefaultNetworkCallback(networkCallback);
            callback = networkCallback;
        } catch (RuntimeException ignored) {
            // 注册失败时不影响其他功能，KickSocketManager 仍按自身重试逻辑运行
        }
    }
}
