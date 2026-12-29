package com.practice.study.data;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 本地会话管理（SharedPreferences）：保存后端签发的 token 与用户信息
 */
public final class SessionManager {

    private static final String PREF_NAME = "practice_session";
    private static final String KEY_TOKEN = "token";
    private static final String KEY_USERNAME = "username";
    private static final String KEY_NICKNAME = "nickname";
    private static final String KEY_ROLE_NAME = "role_name";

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

    public void saveLogin(String token, String username, String nickname, String roleName) {
        prefs.edit()
                .putString(KEY_TOKEN, token)
                .putString(KEY_USERNAME, username == null ? "" : username)
                .putString(KEY_NICKNAME, nickname == null ? "" : nickname)
                .putString(KEY_ROLE_NAME, roleName == null ? "" : roleName)
                .apply();
    }

    public void clearLogin() {
        prefs.edit()
                .remove(KEY_TOKEN)
                .remove(KEY_USERNAME)
                .remove(KEY_NICKNAME)
                .remove(KEY_ROLE_NAME)
                .apply();
    }
}
