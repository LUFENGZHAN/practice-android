package com.practice.study.ui.login;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.practice.study.R;
import com.practice.study.network.ApiClient;
import com.practice.study.network.ApiException;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 注册页：调用 /api/app/auth/register 创建普通用户账号，成功后返回登录页并回填账号
 */
public class RegisterActivity extends AppCompatActivity {

    public static final String EXTRA_USERNAME = "username";

    private static final String USERNAME_PATTERN = "^[a-zA-Z0-9_]{3,32}$";

    private TextInputEditText etUsername;
    private TextInputEditText etNickname;
    private TextInputEditText etPassword;
    private TextInputEditText etConfirmPassword;
    private MaterialButton btnRegister;
    private MaterialButton btnBackLogin;

    private ExecutorService executor;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        executor = Executors.newSingleThreadExecutor();
        setContentView(R.layout.activity_register);
        applyInsets();

        etUsername = findViewById(R.id.et_username);
        etNickname = findViewById(R.id.et_nickname);
        etPassword = findViewById(R.id.et_password);
        etConfirmPassword = findViewById(R.id.et_confirm_password);
        btnRegister = findViewById(R.id.btn_register);
        btnBackLogin = findViewById(R.id.btn_back_login);

        btnRegister.setOnClickListener(v -> attemptRegister());
        btnBackLogin.setOnClickListener(v -> finish());
    }

    private void attemptRegister() {
        String username = textOf(etUsername).trim();
        String nickname = textOf(etNickname).trim();
        String password = textOf(etPassword);
        String confirmPassword = textOf(etConfirmPassword);

        if (!username.matches(USERNAME_PATTERN)) {
            Toast.makeText(this, R.string.toast_username_invalid, Toast.LENGTH_SHORT).show();
            return;
        }
        if (password.length() < 6 || password.length() > 32) {
            Toast.makeText(this, R.string.toast_password_invalid, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!password.equals(confirmPassword)) {
            Toast.makeText(this, R.string.toast_password_mismatch, Toast.LENGTH_SHORT).show();
            return;
        }
        setLoading(true);

        executor.execute(() -> {
            try {
                ApiClient.register(this, username, nickname, password);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    setLoading(false);
                    Toast.makeText(this, R.string.toast_register_success, Toast.LENGTH_SHORT).show();
                    Intent data = new Intent();
                    data.putExtra(EXTRA_USERNAME, username);
                    setResult(RESULT_OK, data);
                    finish();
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
        btnRegister.setEnabled(!loading);
        btnBackLogin.setEnabled(!loading);
        btnRegister.setText(loading ? R.string.action_register_loading : R.string.action_register);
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
