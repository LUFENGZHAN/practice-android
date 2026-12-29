package com.practice.study.net;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import com.practice.study.AppConfig;
import com.practice.study.LoginActivity;
import com.practice.study.R;
import com.practice.study.data.SessionManager;

import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.json.JSONObject;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 强制下线 WebSocket 监听：
 * 登录后保持 /ws?token=xxx 长连接，被其他设备在「登录设备」中下线（或账号被禁用 / 重置密码 / 删除）时，
 * 服务端推送 { type: "KICK_OUT", message }，立即清理本地登录态并跳转登录页（无需等下一次请求返回 401）
 */
public final class KickSocketManager {

    private static final long RECONNECT_DELAY_MS = 3000;
    private static final long HEARTBEAT_INTERVAL_SECONDS = 25;
    /** 与网页端一致：定时调用 /auth/heartbeat，鉴权失效时退出登录（WebSocket 断连 / 后台休眠时的保底） */
    private static final long SESSION_CHECK_INTERVAL_SECONDS = 10;

    private static KickSocketManager instance;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private WebSocketClient client;
    private ScheduledExecutorService heartbeat;
    private ScheduledExecutorService sessionCheck;
    private Context appContext;
    private String currentToken = "";
    private boolean stopped = true;
    private boolean reconnectScheduled;

    private KickSocketManager() {
    }

    public static synchronized KickSocketManager get() {
        if (instance == null) {
            instance = new KickSocketManager();
        }
        return instance;
    }

    /** 建立连接（同 token 已连接时跳过）；任意线程可调用 */
    public synchronized void connect(Context context) {
        appContext = context.getApplicationContext();
        String token = SessionManager.get(appContext).getToken();
        if (token.isEmpty()) {
            return;
        }
        stopped = false;
        reconnectScheduled = false;
        // 登录态心跳：App 回到前台 / 首次连接时立即校验一次，之后每 10 秒校验
        startSessionCheck();
        checkSessionOnce();
        if (client != null && token.equals(currentToken)) {
            return;
        }
        closeClient();
        currentToken = token;
        WebSocketClient ws;
        try {
            ws = new WebSocketClient(URI.create(buildUrl(token))) {
                @Override
                public void onOpen(ServerHandshake handshake) {
                    startHeartbeat(this);
                }

                @Override
                public void onMessage(String message) {
                    handleMessage(message);
                }

                @Override
                public void onClose(int code, String reason, boolean remote) {
                    onSocketClosed(this);
                }

                @Override
                public void onError(Exception ex) {
                    // 连接异常后同样会触发 onClose，由 onSocketClosed 统一重连
                }
            };
        } catch (Exception e) {
            scheduleReconnect();
            return;
        }
        client = ws;
        try {
            ws.connect();
        } catch (Exception e) {
            scheduleReconnect();
        }
    }

    /** token 已更新（无感刷新）后强制用新 token 重连 */
    public synchronized void reconnect(Context context) {
        closeClient();
        connect(context);
    }

    /** 主动断开且不再重连（退出登录 / 被踢下线 / 登录失效时调用） */
    public synchronized void stop() {
        stopped = true;
        reconnectScheduled = false;
        mainHandler.removeCallbacksAndMessages(null);
        stopSessionCheck();
        closeClient();
    }

    private void handleMessage(String message) {
        if (message == null) {
            return;
        }
        try {
            JSONObject json = new JSONObject(message);
            if (!"KICK_OUT".equals(json.optString("type"))) {
                return;
            }
            String text = json.optString("message", "");
            mainHandler.post(() -> handleKickOut(text));
        } catch (Exception ignored) {
            // 非 JSON 或格式异常时忽略（如 PONG）
        }
    }

    private void handleKickOut(String message) {
        if (appContext == null) {
            return;
        }
        // WebSocket 推送与心跳保底可能同时触发，已清理过登录态时避免重复跳转 / 重复提示
        if (!SessionManager.get(appContext).isLoggedIn()) {
            stop();
            return;
        }
        stop();
        SessionManager.get(appContext).clearLogin();
        String text = message == null || message.isEmpty()
                ? appContext.getString(R.string.kick_default_message) : message;
        Toast.makeText(appContext, text, Toast.LENGTH_LONG).show();
        Intent intent = new Intent(appContext, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        appContext.startActivity(intent);
    }

    private synchronized void onSocketClosed(WebSocketClient ws) {
        if (ws != client) {
            return;
        }
        client = null;
        currentToken = "";
        stopHeartbeat();
        if (!stopped && appContext != null && SessionManager.get(appContext).isLoggedIn()) {
            scheduleReconnect();
        }
    }

    private void scheduleReconnect() {
        if (stopped || reconnectScheduled || appContext == null) {
            return;
        }
        reconnectScheduled = true;
        mainHandler.postDelayed(() -> {
            synchronized (KickSocketManager.this) {
                reconnectScheduled = false;
            }
            if (!stopped && appContext != null) {
                connect(appContext);
            }
        }, RECONNECT_DELAY_MS);
    }

    private void startHeartbeat(WebSocketClient ws) {
        stopHeartbeat();
        heartbeat = Executors.newSingleThreadScheduledExecutor();
        heartbeat.scheduleAtFixedRate(() -> {
            try {
                if (ws.isOpen()) {
                    ws.send("{\"type\":\"PING\"}");
                }
            } catch (Exception ignored) {
                // 发送失败时由 onClose 重连
            }
        }, HEARTBEAT_INTERVAL_SECONDS, HEARTBEAT_INTERVAL_SECONDS, TimeUnit.SECONDS);
    }

    private void stopHeartbeat() {
        if (heartbeat != null) {
            heartbeat.shutdownNow();
            heartbeat = null;
        }
    }

    /** 启动定时登录态校验（同一时间只保留一个调度线程） */
    private synchronized void startSessionCheck() {
        if (sessionCheck != null && !sessionCheck.isShutdown()) {
            return;
        }
        sessionCheck = Executors.newSingleThreadScheduledExecutor();
        sessionCheck.scheduleAtFixedRate(this::syncSession, SESSION_CHECK_INTERVAL_SECONDS, SESSION_CHECK_INTERVAL_SECONDS, TimeUnit.SECONDS);
    }

    private void checkSessionOnce() {
        ScheduledExecutorService executor = sessionCheck;
        if (executor != null && !executor.isShutdown()) {
            executor.execute(this::syncSession);
        }
    }

    private void stopSessionCheck() {
        if (sessionCheck != null) {
            sessionCheck.shutdownNow();
            sessionCheck = null;
        }
    }

    /** 调用 /auth/heartbeat：401（被踢下线 / 过期且刷新失败 / 禁用等）时清理登录态并回登录页 */
    private void syncSession() {
        Context context = appContext;
        if (stopped || context == null || !SessionManager.get(context).isLoggedIn()) {
            return;
        }
        try {
            ApiClient.heartbeat(context);
        } catch (ApiException e) {
            if (e.isUnauthorized()) {
                mainHandler.post(() -> handleKickOut(e.getMessage()));
            }
        } catch (Exception ignored) {
            // 网络异常时忽略，下次心跳继续校验
        }
    }

    private void closeClient() {
        stopHeartbeat();
        WebSocketClient ws = client;
        client = null;
        currentToken = "";
        if (ws != null) {
            try {
                ws.close();
            } catch (Exception ignored) {
                // 忽略关闭异常
            }
        }
    }

    private static String buildUrl(String token) throws Exception {
        String base = AppConfig.API_BASE_URL.replaceAll("/+$", "");
        String wsBase;
        if (base.startsWith("https://")) {
            wsBase = "wss://" + base.substring("https://".length());
        } else if (base.startsWith("http://")) {
            wsBase = "ws://" + base.substring("http://".length());
        } else {
            wsBase = base;
        }
        return wsBase + "/ws?token=" + URLEncoder.encode(token, StandardCharsets.UTF_8.name());
    }
}
