package com.practice.study.ui.login;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.practice.study.R;
import com.practice.study.data.SessionManager;
import com.practice.study.network.ApiClient;
import com.practice.study.network.ApiException;
import com.practice.study.ui.main.MainActivity;

import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 登录页：账号密码登录（调用 /api/app/auth/login），可跳转注册页
 */
public class LoginActivity extends AppCompatActivity {

    private TextInputEditText etUsername;
    private TextInputEditText etPassword;
    private MaterialButton btnLogin;
    private MaterialButton btnGoRegister;

    private SessionManager session;
    private ExecutorService executor;

    private final ActivityResultLauncher<Intent> registerLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() != RESULT_OK || result.getData() == null) {
                    return;
                }
                String username = result.getData().getStringExtra(RegisterActivity.EXTRA_USERNAME);
                if (!TextUtils.isEmpty(username)) {
                    etUsername.setText(username);
                }
                etPassword.setText("");
                etPassword.requestFocus();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        session = SessionManager.get(this);
        executor = Executors.newSingleThreadExecutor();
        // 本地已有登录态时直接进入主框架，由「我的」页校验有效性（失效会自动回到登录页）
        if (session.isLoggedIn()) {
            openMain();
            return;
        }
        setContentView(R.layout.activity_login);
        applyInsets();

        etUsername = findViewById(R.id.et_username);
        etPassword = findViewById(R.id.et_password);
        btnLogin = findViewById(R.id.btn_login);
        btnGoRegister = findViewById(R.id.btn_go_register);

        prefillFromIntent(getIntent());

        btnLogin.setOnClickListener(v -> attemptLogin());
        btnGoRegister.setOnClickListener(v -> registerLauncher.launch(new Intent(this, RegisterActivity.class)));
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (session == null) {
            return;
        }
        if (session.isLoggedIn()) {
            openMain();
            return;
        }
        if (etUsername != null) {
            etPassword.setText("");
            prefillFromIntent(intent);
        }
    }

    private void prefillFromIntent(Intent intent) {
        if (intent == null) {
            return;
        }
        String username = intent.getStringExtra(RegisterActivity.EXTRA_USERNAME);
        if (!TextUtils.isEmpty(username)) {
            etUsername.setText(username);
        }
    }

    private void attemptLogin() {
        String username = textOf(etUsername).trim();
        String password = textOf(etPassword);
        if (username.isEmpty() || password.isEmpty()) {
            Toast.makeText(this, R.string.toast_need_username_password, Toast.LENGTH_SHORT).show();
            return;
        }
        setLoading(true);

        executor.execute(() -> {
            try {
                JSONObject data = ApiClient.login(this, username, password);
                String token = data == null ? "" : data.optString("tokenValue", "");
                if (token.isEmpty()) {
                    throw new ApiException(0, "登录响应异常，未获取到登录凭证");
                }
                JSONObject user = data.optJSONObject("user");
                session.saveLogin(
                        token,
                        data == null ? "" : data.optString("refreshToken", ""),
                        user == null ? username : user.optString("username", username),
                        user == null ? "" : user.optString("nickname", ""),
                        user == null ? "" : user.optString("roleName", "")
                );
                session.saveAvatar(user == null ? "" : user.optString("avatar", ""));
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    setLoading(false);
                    Toast.makeText(this, R.string.toast_login_success, Toast.LENGTH_SHORT).show();
                    openMain();
                });
            } catch (ApiException e) {
                showError(e.getMessage());
            } catch (Exception e) {
                showError(getString(R.string.toast_network_error));
            }
        });
    }

    private void showError(String message) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            setLoading(false);
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        });
    }

    private void setLoading(boolean loading) {
        btnLogin.setEnabled(!loading);
        btnGoRegister.setEnabled(!loading);
        btnLogin.setText(loading ? R.string.action_login_loading : R.string.action_login);
    }

    private void openMain() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    private void applyInsets() {
        View root = findViewById(R.id.root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
    }

    private static String textOf(TextInputEditText view) {
        return view.getText() == null ? "" : view.getText().toString();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (executor != null) {
            executor.shutdownNow();
        }
    }
}
