package com.practice.study.data;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 本地会话管理（SharedPreferences）：保存后端签发的 token 与用户信息
 */
public final class SessionManager {

    private static final String PREF_NAME = "practice_session";
    private static final String KEY_TOKEN = "token";
    private static final String KEY_REFRESH_TOKEN = "refresh_token";
    private static final String KEY_USERNAME = "username";
    private static final String KEY_NICKNAME = "nickname";
    private static final String KEY_ROLE_NAME = "role_name";
    private static final String KEY_AVATAR = "avatar";

    private static SessionManager instance;

    private final SharedPreferences prefs;

    private SessionManager(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static synchronized SessionManager get(Context context) {
        if (instance == null) {
            instance = new SessionManager(context);
        }
        return instance;
    }

    public String getToken() {
        return prefs.getString(KEY_TOKEN, "");
    }

    /** 无感刷新凭证：登录时后端下发，登录过期时用它静默换取新 token */
    public String getRefreshToken() {
        return prefs.getString(KEY_REFRESH_TOKEN, "");
    }

    public boolean isLoggedIn() {
        return !getToken().isEmpty();
    }

    public String getUsername() {
        return prefs.getString(KEY_USERNAME, "");
    }

    public String getNickname() {
        return prefs.getString(KEY_NICKNAME, "");
    }

    public String getRoleName() {
        return prefs.getString(KEY_ROLE_NAME, "");
    }

    /** 头像地址（后端返回的 /uploads/... 相对路径，空串表示未上传头像） */
    public String getAvatar() {
        return prefs.getString(KEY_AVATAR, "");
    }

    /** 单独更新头像地址（登录或拉取个人资料时同步，不影响其他用户信息） */
    public void saveAvatar(String avatar) {
        prefs.edit()
                .putString(KEY_AVATAR, avatar == null ? "" : avatar)
                .apply();
    }

    public void saveLogin(String token, String refreshToken, String username, String nickname, String roleName) {
        prefs.edit()
                .putString(KEY_TOKEN, token == null ? "" : token)
                .putString(KEY_REFRESH_TOKEN, refreshToken == null ? "" : refreshToken)
                .putString(KEY_USERNAME, username == null ? "" : username)
                .putString(KEY_NICKNAME, nickname == null ? "" : nickname)
                .putString(KEY_ROLE_NAME, roleName == null ? "" : roleName)
                .apply();
    }

    /** 无感刷新成功后只替换登录凭证，保留用户信息 */
    public void updateTokens(String token, String refreshToken) {
        prefs.edit()
                .putString(KEY_TOKEN, token == null ? "" : token)
                .putString(KEY_REFRESH_TOKEN, refreshToken == null ? "" : refreshToken)
                .apply();
    }

    public void clearLogin() {
        prefs.edit()
                .remove(KEY_TOKEN)
                .remove(KEY_REFRESH_TOKEN)
                .remove(KEY_USERNAME)
                .remove(KEY_NICKNAME)
                .remove(KEY_ROLE_NAME)
                .remove(KEY_AVATAR)
                .apply();
    }
}
