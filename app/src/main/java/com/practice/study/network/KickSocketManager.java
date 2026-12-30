package com.practice.study.network;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import com.practice.study.common.AppConfig;
import com.practice.study.data.SessionManager;
import com.practice.study.ui.login.LoginActivity;
import com.practice.study.R;

import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.json.JSONObject;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

/**
 * 强制下线 WebSocket 监听：
 * 登录后保持 /ws?token=xxx 长连接，被其他设备在「登录设备」中下线（或账号被禁用 / 重置密码 / 删除）时，
 * 服务端推送 { type: "KICK_OUT", message }，立即清理本地登录态并跳转登录页（无需等下一次请求返回 401）
 *
 * 线程模型：连接、关闭等可能阻塞的操作统一在后台单线程 wsExecutor 顺序执行；
 * WebSocket 回调（onOpen / onClose 等）只向 wsExecutor 投递任务，不直接加锁等待主线程；
 * 主线程只负责登录态清理与界面跳转，避免与读写线程互等导致主线程卡死（ANR）
 */
public final class KickSocketManager {

    private static final long RECONNECT_DELAY_MS = 3000;
    private static final long HEARTBEAT_INTERVAL_SECONDS = 25;
    /** 与网页端一致：定时调用 /api/app/auth/heartbeat，鉴权失效时退出登录（WebSocket 断连 / 后台休眠时的保底） */
    private static final long SESSION_CHECK_INTERVAL_SECONDS = 10;
    private static final long CONNECT_TIMEOUT_SECONDS = 10;

    private static KickSocketManager instance;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    /** 所有 WebSocket 生命周期操作都在该后台线程按顺序执行，避免阻塞主线程 */
    private final ExecutorService wsExecutor = Executors.newSingleThreadExecutor(daemonFactory("kick-ws"));
    /** 仅保护跨线程状态标记，临界区内不执行任何阻塞 IO 或外部回调 */
    private final Object lock = new Object();

    /** 以下字段只在 wsExecutor 线程读写 */
    private WebSocketClient client;
    private ScheduledExecutorService heartbeat;
    private ScheduledExecutorService sessionCheck;
    private String currentToken = "";

    private volatile Context appContext;
    private volatile boolean stopped = true;
    /** 系统默认网络是否可用（由全局 NetworkMonitor 维护） */
    private volatile boolean networkAvailable = true;
    private boolean reconnectScheduled;

    /** 延迟重连任务：断网时会被移除，网络恢复后由 onNetworkAvailable 立即重连 */
    private final Runnable reconnectTask = () -> {
        synchronized (lock) {
            reconnectScheduled = false;
            if (stopped || appContext == null || !networkAvailable) {
                return;
            }
        }
        // connect 只投递到后台线程，主线程不做网络操作
        connect(appContext);
    };

    private KickSocketManager() {
    }

    public static synchronized KickSocketManager get() {
        if (instance == null) {
            instance = new KickSocketManager();
        }
        return instance;
    }

    /** 建立连接（同 token 已连接时跳过）；任意线程可调用，不会阻塞调用线程 */
    public void connect(Context context) {
        Context ctx = context.getApplicationContext();
        appContext = ctx;
        stopped = false;
        wsExecutor.execute(() -> doConnect(ctx));
    }

    /** token 已更新（无感刷新）后强制用新 token 重连；不会阻塞调用线程 */
    public void reconnect(Context context) {
        Context ctx = context.getApplicationContext();
        appContext = ctx;
        wsExecutor.execute(() -> {
            if (stopped) {
                return;
            }
            closeClient();
            doConnect(ctx);
        });
    }

    /** 主动断开且不再重连（退出登录 / 被踢下线 / 登录失效时调用）；不会阻塞调用线程 */
    public void stop() {
        synchronized (lock) {
            stopped = true;
            reconnectScheduled = false;
        }
        mainHandler.removeCallbacksAndMessages(null);
        wsExecutor.execute(this::doStop);
    }

    /** 全局网络监控：网络恢复 / 切网后废弃旧连接并按当前 token 立即重建，不等重试定时器 */
    public void onNetworkAvailable() {
        synchronized (lock) {
            networkAvailable = true;
        }
        mainHandler.removeCallbacks(reconnectTask);
        wsExecutor.execute(() -> {
            Context ctx = appContext;
            synchronized (lock) {
                reconnectScheduled = false;
            }
            if (stopped || ctx == null || !SessionManager.get(ctx).isLoggedIn()) {
                return;
            }
            // 旧 socket 可能绑定在原网络已成僵尸连接：主动关闭后立即重建
            closeClient();
            doConnect(ctx);
        });
    }

    /** 全局网络监控：网络断开时停止重连并清理连接，恢复后由 onNetworkAvailable 触发重建 */
    public void onNetworkLost() {
        synchronized (lock) {
            networkAvailable = false;
            reconnectScheduled = false;
        }
        mainHandler.removeCallbacks(reconnectTask);
        wsExecutor.execute(() -> {
            stopHeartbeat();
            closeClient();
        });
    }

    // ---------------- WebSocket 生命周期（均在 wsExecutor 线程执行） ----------------

    private void doConnect(Context ctx) {
        if (stopped) {
            return;
        }
        String token = SessionManager.get(ctx).getToken();
        if (token.isEmpty()) {
            return;
        }
        // 登录态心跳：App 回到前台 / 首次连接时立即校验一次，之后每 10 秒校验
        startSessionCheck();
        checkSessionOnce();
        if (client != null && token.equals(currentToken)) {
            return;
        }
        closeClient();
        if (stopped) {
            return;
        }
        WebSocketClient ws;
        try {
            ws = new WebSocketClient(URI.create(buildUrl(token))) {
                @Override
                public void onOpen(ServerHandshake handshake) {
                    wsExecutor.execute(() -> startHeartbeat(this));
                }

                @Override
                public void onMessage(String message) {
                    handleMessage(message);
                }

                @Override
                public void onClose(int code, String reason, boolean remote) {
                    // 回调运行在 WebSocket 读写线程：只投递到后台线程，不在此加锁或等待
                    wsExecutor.execute(() -> onSocketClosed(this));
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
        currentToken = token;
        try {
            boolean connected = ws.connectBlocking(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!connected) {
                closeClient();
                scheduleReconnect();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            closeClient();
        } catch (Exception e) {
            closeClient();
            scheduleReconnect();
        }
    }

    private void doStop() {
        stopSessionCheck();
        closeClient();
    }

    private void onSocketClosed(WebSocketClient ws) {
        if (ws != client) {
            return;
        }
        client = null;
        currentToken = "";
        stopHeartbeat();
        Context ctx = appContext;
        if (!stopped && ctx != null && SessionManager.get(ctx).isLoggedIn()) {
            scheduleReconnect();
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

    private void scheduleReconnect() {
        synchronized (lock) {
            if (stopped || reconnectScheduled || appContext == null || !networkAvailable) {
                return;
            }
            reconnectScheduled = true;
        }
        mainHandler.removeCallbacks(reconnectTask);
        mainHandler.postDelayed(reconnectTask, RECONNECT_DELAY_MS);
    }

    // ---------------- 心跳与前台保底校验 ----------------

    private void startHeartbeat(WebSocketClient ws) {
        stopHeartbeat();
        heartbeat = Executors.newSingleThreadScheduledExecutor(daemonFactory("kick-ws-ping"));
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
    private void startSessionCheck() {
        if (sessionCheck != null && !sessionCheck.isShutdown()) {
            return;
        }
        sessionCheck = Executors.newSingleThreadScheduledExecutor(daemonFactory("kick-session-check"));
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

    /** 调用 /api/app/auth/heartbeat：401（被踢下线 / 过期且刷新失败 / 禁用等）时清理登录态并回登录页 */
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

    // ---------------- 被踢下线处理 ----------------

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

    /** 主线程只做登录态清理与界面跳转，不执行任何 WebSocket 关闭/网络操作 */
    private void handleKickOut(String message) {
        Context context = appContext;
        if (context == null) {
            return;
        }
        // WebSocket 推送与心跳保底可能同时触发，已清理过登录态时避免重复跳转 / 重复提示
        if (!SessionManager.get(context).isLoggedIn()) {
            stop();
            return;
        }
        stop();
        SessionManager.get(context).clearLogin();
        String text = message == null || message.isEmpty()
                ? context.getString(R.string.kick_default_message) : message;
        Toast.makeText(context, text, Toast.LENGTH_LONG).show();
        Intent intent = new Intent(context, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        context.startActivity(intent);
    }

    private static ThreadFactory daemonFactory(String name) {
        return runnable -> {
            Thread thread = new Thread(runnable, name);
            thread.setDaemon(true);
            return thread;
        };
    }

    private static String buildUrl(String token) throws Exception {
        // API_BASE_URL 只配置服务地址（如 http://host），WebSocket 固定走站点根路径 /ws
        URI base = URI.create(AppConfig.API_BASE_URL);
        String scheme = "https".equalsIgnoreCase(base.getScheme()) ? "wss" : "ws";
        int port = base.getPort();
        String authority = port > 0 ? base.getHost() + ":" + port : base.getHost();
        return scheme + "://" + authority + "/ws?token=" + URLEncoder.encode(token, StandardCharsets.UTF_8.name());
    }
}
