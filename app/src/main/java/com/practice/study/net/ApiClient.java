package com.practice.study.net;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;

import com.practice.study.AppConfig;
import com.practice.study.data.SessionManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * 后端接口封装（HttpURLConnection + org.json，无额外网络库依赖）
 * 服务器地址统一取自 {@link AppConfig#API_BASE_URL}
 * 后端统一响应 { code, msg, data }，code == 200 时返回 data，否则抛出 ApiException
 */
public final class ApiClient {

    private static final int TIMEOUT_MS = 15000;
    /** 显式声明 Android UA，后端据此识别设备类型为 H5，与 Web 端（PC）会话互不互斥 */
    private static final String USER_AGENT = "PracticeApp/1.0 (Android)";
    /** 多个线程同时遇到 401 时只刷新一次，避免重复消耗一次性 refreshToken */
    private static final Object REFRESH_LOCK = new Object();

    private ApiClient() {
    }

    /** 账号密码登录：返回 { tokenName, tokenValue, expiresIn, user } */
    public static JSONObject login(Context context, String username, String password)
            throws ApiException, IOException, JSONException {
        JSONObject body = new JSONObject();
        body.put("username", username);
        body.put("password", password);
        return request(context, "POST", "/auth/login", body, false);
    }

    /** 自助注册：新账号默认普通用户角色 */
    public static JSONObject register(Context context, String username, String nickname, String password)
            throws ApiException, IOException, JSONException {
        JSONObject body = new JSONObject();
        body.put("username", username);
        body.put("nickname", nickname == null ? "" : nickname);
        body.put("password", password);
        return request(context, "POST", "/auth/register", body, false);
    }

    /** 当前登录用户信息（含 roleName、permissions） */
    public static JSONObject profile(Context context) throws ApiException, IOException, JSONException {
        return request(context, "GET", "/auth/profile", null, true);
    }

    public static void logout(Context context) throws ApiException, IOException, JSONException {
        request(context, "POST", "/auth/logout", null, true);
    }

    /** 心跳检测：token 过期 / 被踢下线 / 账号被禁用时返回 401（由 ApiException 抛出） */
    public static void heartbeat(Context context) throws ApiException, IOException, JSONException {
        requestData(context, "GET", "/auth/heartbeat", null, true);
    }

    /**
     * App 扫码上报：将 ticket 标记为已扫描（SCANNED），网页端随即展示「已扫描，待确认」
     */
    public static void reportQrScanned(Context context, String ticket)
            throws ApiException, IOException, JSONException {
        JSONObject body = new JSONObject();
        body.put("ticket", ticket);
        request(context, "POST", "/auth/qr/scan", body, true);
    }

    /**
     * App 确认登录网页端：需携带 App 当前登录 token，ticket 来自网页登录二维码
     */
    public static void confirmQrLogin(Context context, String ticket)
            throws ApiException, IOException, JSONException {
        JSONObject body = new JSONObject();
        body.put("ticket", ticket);
        request(context, "POST", "/auth/qr/confirm", body, true);
    }

    /**
     * App 取消登录网页端：本次扫码登录作废，网页端展示「已取消登录」
     */
    public static void cancelQrLogin(Context context, String ticket)
            throws ApiException, IOException, JSONException {
        JSONObject body = new JSONObject();
        body.put("ticket", ticket);
        request(context, "POST", "/auth/qr/cancel", body, true);
    }

    /** 当前账号在线登录设备列表（元素含 tokenValue、device、ip、loginAt、current） */
    public static JSONArray sessions(Context context) throws ApiException, IOException, JSONException {
        Object data = requestData(context, "GET", "/auth/sessions", null, true);
        return data instanceof JSONArray ? (JSONArray) data : new JSONArray();
    }

    /** 将指定会话下线（仅可操作当前账号自己的其他设备，传 SessionVO.tokenValue） */
    public static void kickSession(Context context, String tokenValue)
            throws ApiException, IOException, JSONException {
        JSONObject body = new JSONObject();
        body.put("tokenValue", tokenValue);
        requestData(context, "POST", "/auth/sessions/kick", body, true);
    }

    /**
     * 下载头像并居中裁剪为圆形 Bitmap（/uploads/** 免登录，无需携带 token）；
     * avatar 为后端返回的相对路径（如 /uploads/2026/12/xxx.png）或完整 URL
     */
    public static Bitmap fetchCircularBitmap(String avatar) throws IOException {
        String url = avatar.startsWith("http://") || avatar.startsWith("https://")
                ? avatar : AppConfig.API_BASE_URL + avatar;
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(TIMEOUT_MS);
        connection.setReadTimeout(TIMEOUT_MS);
        connection.setRequestProperty("User-Agent", USER_AGENT);
        try {
            int httpCode = connection.getResponseCode();
            if (httpCode < 200 || httpCode >= 300) {
                throw new IOException("加载图片失败（HTTP " + httpCode + "）");
            }
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream stream = connection.getInputStream()) {
                BitmapFactory.decodeStream(stream, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                throw new IOException("图片内容无效");
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = computeSampleSize(Math.min(bounds.outWidth, bounds.outHeight), 256);
            Bitmap source;
            try (InputStream stream = connection.getInputStream()) {
                source = BitmapFactory.decodeStream(stream, null, options);
            }
            if (source == null) {
                throw new IOException("图片解码失败");
            }
            return cropCircle(source);
        } finally {
            connection.disconnect();
        }
    }

    private static int computeSampleSize(int minSide, int targetSide) {
        int sampleSize = 1;
        while (minSide / (sampleSize * 2) >= targetSide) {
            sampleSize *= 2;
        }
        return sampleSize;
    }

    /** 以短边为直径居中裁剪为圆形，避免头像显示为方形 */
    private static Bitmap cropCircle(Bitmap source) {
        int size = Math.min(source.getWidth(), source.getHeight());
        Bitmap output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        BitmapShader shader = new BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix matrix = new Matrix();
        matrix.setTranslate((size - source.getWidth()) / 2f, (size - source.getHeight()) / 2f);
        shader.setLocalMatrix(matrix);
        paint.setShader(shader);
        float radius = size / 2f;
        canvas.drawCircle(radius, radius, radius, paint);
        if (source != output) {
            source.recycle();
        }
        return output;
    }

    /**
     * 统一请求入口：携带登录凭证的请求若遇到 401（登录过期 / 凭证无效），
     * 先用本地 refreshToken 静默换新 token 并自动重试一次（无感刷新）；
     * 被顶下线 / 被踢 / 账号禁用 / 刷新失败等不可恢复场景直接抛出原异常。
     */
    private static JSONObject request(Context context, String method, String path,
                                      JSONObject body, boolean withAuth)
            throws ApiException, IOException, JSONException {
        Object data = requestData(context, method, path, body, withAuth);
        return data instanceof JSONObject ? (JSONObject) data : null;
    }

    /** 返回 data 原始节点（JSONObject / JSONArray / null），遇到登录过期时静默刷新重试 */
    private static Object requestData(Context context, String method, String path,
                                      JSONObject body, boolean withAuth)
            throws ApiException, IOException, JSONException {
        String usedToken = withAuth ? SessionManager.get(context).getToken() : "";
        try {
            return executeData(context, method, path, body, withAuth);
        } catch (ApiException e) {
            if (!withAuth || !canRefresh(e)) {
                throw e;
            }
            if (!tryRefresh(context, usedToken)) {
                throw e;
            }
            return executeData(context, method, path, body, withAuth);
        }
    }

    /** 仅登录过期 / 凭证无效类 401 才尝试刷新；被顶下线、被踢、冻结、禁用、用户不存在直接失败 */
    private static boolean canRefresh(ApiException e) {
        if (e.getCode() != 401) {
            return false;
        }
        String message = e.getMessage() == null ? "" : e.getMessage();
        if (message.contains("其他设备") || message.contains("强制下线")
                || message.contains("冻结") || message.contains("禁用") || message.contains("不存在")) {
            return false;
        }
        return message.contains("过期") || message.contains("请先登录")
                || message.contains("无效") || message.contains("格式错误");
    }

    /**
     * 无感刷新：用本地 refreshToken 调 /auth/refresh 换新 token 并保存到本地。
     * 若其他线程已刷新过（本地 token 已变化）则直接视为刷新成功，由调用方重试原请求
     */
    private static boolean tryRefresh(Context context, String failedToken) {
        synchronized (REFRESH_LOCK) {
            SessionManager session = SessionManager.get(context);
            String currentToken = session.getToken();
            if (!currentToken.isEmpty() && !currentToken.equals(failedToken)) {
                return true;
            }
            String refreshToken = session.getRefreshToken();
            if (refreshToken.isEmpty()) {
                return false;
            }
            try {
                JSONObject body = new JSONObject();
                body.put("refreshToken", refreshToken);
                Object result = executeData(context, "POST", "/auth/refresh", body, false);
                JSONObject data = result instanceof JSONObject ? (JSONObject) result : null;
                String newToken = data == null ? "" : data.optString("tokenValue", "");
                if (newToken.isEmpty()) {
                    return false;
                }
                String newRefreshToken = data.optString("refreshToken", "");
                session.updateTokens(newToken, newRefreshToken.isEmpty() ? refreshToken : newRefreshToken);
                // token 已更换：强制下线 WebSocket 需用新 token 重连，确保服务端能按新 token 推送
                KickSocketManager.get().reconnect(context.getApplicationContext());
                return true;
            } catch (Exception e) {
                return false;
            }
        }
    }

    /** @param withAuth 是否携带 Authorization: Bearer token */
    private static Object executeData(Context context, String method, String path,
                                      JSONObject body, boolean withAuth)
            throws ApiException, IOException, JSONException {
        SessionManager session = SessionManager.get(context);
        HttpURLConnection connection = null;
        try {
            URL url = new URL(AppConfig.API_BASE_URL + path);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod(method);
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", USER_AGENT);
            if (withAuth) {
                String token = session.getToken();
                if (!token.isEmpty()) {
                    connection.setRequestProperty("Authorization", "Bearer " + token);
                }
            }
            if (body != null && ("POST".equals(method) || "PUT".equals(method))) {
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
                try (OutputStream out = connection.getOutputStream()) {
                    out.write(payload);
                }
            }

            int httpCode = connection.getResponseCode();
            InputStream stream = httpCode >= 400 ? connection.getErrorStream() : connection.getInputStream();
            String text = readAll(stream);
            if (text.isEmpty()) {
                if (httpCode >= 200 && httpCode < 300) {
                    return null;
                }
                throw new ApiException(httpCode, "请求失败（HTTP " + httpCode + "）");
            }

            JSONObject json;
            try {
                json = new JSONObject(text);
            } catch (JSONException e) {
                throw new ApiException(httpCode, "服务器返回格式异常（HTTP " + httpCode + "）");
            }
            int code = json.optInt("code", httpCode);
            String message = json.optString("msg", "请求失败（HTTP " + httpCode + "）");
            if (httpCode >= 200 && httpCode < 300 && code == 200) {
                Object data = json.opt("data");
                if (data instanceof JSONObject || data instanceof JSONArray) {
                    return data;
                }
                return null;
            }
            throw new ApiException(code != 0 ? code : httpCode, message);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String readAll(InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line);
            }
        }
        return builder.toString();
    }
}
