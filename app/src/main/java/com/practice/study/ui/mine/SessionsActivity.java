package com.practice.study.ui.mine;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.practice.study.R;
import com.practice.study.data.SessionManager;
import com.practice.study.network.ApiClient;
import com.practice.study.network.ApiException;
import com.practice.study.network.KickSocketManager;
import com.practice.study.ui.login.LoginActivity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 登录设备：展示当前账号所有在线设备（当前设备带标识），并可将其他设备下线
 * 对应后端 GET /api/app/auth/sessions、POST /api/app/auth/sessions/kick
 */
public class SessionsActivity extends AppCompatActivity {

    private LinearLayout container;
    private ProgressBar progress;
    private TextView tvEmpty;
    private ExecutorService executor;
    private boolean loading;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_sessions);
        applyInsets();
        executor = Executors.newSingleThreadExecutor();

        container = findViewById(R.id.container);
        progress = findViewById(R.id.progress);
        tvEmpty = findViewById(R.id.tv_empty);

        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_refresh).setOnClickListener(v -> loadSessions());

        loadSessions();
    }

    // ---------------- 加载设备列表 ----------------

    private void loadSessions() {
        if (loading) {
            return;
        }
        loading = true;
        progress.setVisibility(View.VISIBLE);
        tvEmpty.setVisibility(View.GONE);
        executor.execute(() -> {
            try {
                JSONArray sessions = ApiClient.sessions(this);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    loading = false;
                    progress.setVisibility(View.GONE);
                    renderSessions(sessions);
                });
            } catch (ApiException e) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    loading = false;
                    progress.setVisibility(View.GONE);
                    if (e.isUnauthorized()) {
                        handleSessionInvalid(e.getMessage());
                    } else {
                        Toast.makeText(this, getString(R.string.devices_load_failed, e.getMessage()),
                                Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    loading = false;
                    progress.setVisibility(View.GONE);
                    Toast.makeText(this, R.string.toast_network_error, Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void renderSessions(JSONArray sessions) {
        container.removeAllViews();
        tvEmpty.setVisibility(sessions.length() == 0 ? View.VISIBLE : View.GONE);
        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < sessions.length(); i++) {
            JSONObject item = sessions.optJSONObject(i);
            if (item == null) {
                continue;
            }
            container.addView(buildItem(inflater, item));
        }
    }

    private View buildItem(LayoutInflater inflater, JSONObject item) {
        View view = inflater.inflate(R.layout.item_session, container, false);
        boolean current = item.optBoolean("current", false);
        String deviceName = item.optString("device", "");
        if (TextUtils.isEmpty(deviceName)) {
            deviceName = getString(R.string.devices_unknown);
        }
        String device = deviceName;
        String ip = item.optString("ip", "");
        String loginAt = item.optString("loginAt", "");
        String tokenValue = item.optString("tokenValue", "");

        View dot = view.findViewById(R.id.dot);
        TextView tvDevice = view.findViewById(R.id.tv_device);
        TextView tvCurrentTag = view.findViewById(R.id.tv_current_tag);
        View btnKick = view.findViewById(R.id.btn_kick);
        TextView tvIp = view.findViewById(R.id.tv_ip);
        TextView tvTime = view.findViewById(R.id.tv_time);

        dot.setBackgroundTintList(ContextCompat.getColorStateList(
                this, current ? R.color.dot_current : R.color.dot_online));
        tvDevice.setText(device);
        tvIp.setText(getString(R.string.devices_ip, TextUtils.isEmpty(ip) ? "-" : ip));
        tvTime.setText(getString(R.string.devices_login_at, TextUtils.isEmpty(loginAt) ? "-" : loginAt));

        if (current) {
            tvCurrentTag.setVisibility(View.VISIBLE);
            btnKick.setVisibility(View.GONE);
        } else {
            tvCurrentTag.setVisibility(View.GONE);
            btnKick.setVisibility(View.VISIBLE);
            btnKick.setOnClickListener(v -> confirmKick(device, tokenValue));
        }
        return view;
    }

    // ---------------- 下线其他设备 ----------------

    private void confirmKick(String device, String tokenValue) {
        if (TextUtils.isEmpty(tokenValue)) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.devices_kick_title)
                .setMessage(getString(R.string.devices_kick_message, device))
                .setPositiveButton(R.string.devices_kick_confirm, (dialog, which) -> kickSession(tokenValue))
                .setNegativeButton(R.string.devices_kick_cancel, null)
                .show();
    }

    private void kickSession(String tokenValue) {
        executor.execute(() -> {
            try {
                ApiClient.kickSession(this, tokenValue);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    Toast.makeText(this, R.string.devices_kick_success, Toast.LENGTH_SHORT).show();
                    loadSessions();
                });
            } catch (ApiException e) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    if (e.isUnauthorized()) {
                        handleSessionInvalid(e.getMessage());
                    } else {
                        Toast.makeText(this, getString(R.string.devices_kick_failed, e.getMessage()),
                                Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    Toast.makeText(this, R.string.toast_network_error, Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    /** 登录失效（被顶下线 / 被踢 / 刷新失败）统一清理本地登录态并回到登录页 */
    private void handleSessionInvalid(String message) {
        if (!TextUtils.isEmpty(message)) {
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        }
        KickSocketManager.get().stop();
        SessionManager.get(this).clearLogin();
        Intent intent = new Intent(this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
        finish();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 保底：后台收到强制下线通知并清空登录态后，回到页面时直接回到登录页
        if (!SessionManager.get(this).isLoggedIn()) {
            handleSessionInvalid(null);
            return;
        }
        KickSocketManager.get().connect(getApplicationContext());
    }

    private void applyInsets() {
        View root = findViewById(R.id.root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (executor != null) {
            executor.shutdownNow();
        }
    }
}
