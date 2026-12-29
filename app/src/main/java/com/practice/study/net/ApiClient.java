package com.practice.study.net;

import android.content.Context;

import com.practice.study.AppConfig;
import com.practice.study.data.SessionManager;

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

    /** @param withAuth 是否携带 Authorization: Bearer token */
    private static JSONObject request(Context context, String method, String path,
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
                return json.optJSONObject("data");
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
