package com.practice.study.ui;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.practice.study.MainActivity;
import com.practice.study.R;
import com.practice.study.data.SessionManager;
import com.practice.study.net.ApiClient;
import com.practice.study.net.ApiException;

import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 我的：账号信息、刷新登录状态、退出登录 */
public class MineFragment extends Fragment {

    private SessionManager session;
    private ExecutorService executor;
    private TextView tvAccount;
    private TextView tvMeta;
    private MaterialButton btnRefresh;
    private MaterialButton btnLogout;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_mine, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        session = SessionManager.get(requireContext());
        executor = Executors.newSingleThreadExecutor();
        tvAccount = view.findViewById(R.id.tv_account);
        tvMeta = view.findViewById(R.id.tv_meta);
        btnRefresh = view.findViewById(R.id.btn_refresh);
        btnLogout = view.findViewById(R.id.btn_logout);

        btnRefresh.setOnClickListener(v -> refreshProfile(true));
        btnLogout.setOnClickListener(v -> doLogout());

        renderAccount();
        refreshProfile(false);
    }

    private void renderAccount() {
        String username = session.getUsername();
        String nickname = session.getNickname();
        String roleName = session.getRoleName();
        tvAccount.setText(TextUtils.isEmpty(nickname) ? (TextUtils.isEmpty(username) ? "未登录" : username) : nickname);

        StringBuilder meta = new StringBuilder();
        meta.append("账号：").append(TextUtils.isEmpty(username) ? "-" : username);
        meta.append("　角色：").append(TextUtils.isEmpty(roleName) ? "-" : roleName);
        tvMeta.setText(meta.toString());
    }

    /** 拉取 /auth/profile 校验登录态并刷新账号信息；401 表示被顶下线或登录过期 */
    private void refreshProfile(boolean userTriggered) {
        if (!session.isLoggedIn()) {
            handleSessionInvalid();
            return;
        }
        if (userTriggered) {
            setButtonsEnabled(false);
        }
        executor.execute(() -> {
            try {
                JSONObject data = ApiClient.profile(requireContext());
                if (data != null) {
                    session.saveLogin(
                            session.getToken(),
                            data.optString("username", session.getUsername()),
                            data.optString("nickname", session.getNickname()),
                            data.optString("roleName", session.getRoleName())
                    );
                }
                postToUi(() -> {
                    setButtonsEnabled(true);
                    renderAccount();
                    if (userTriggered) {
                        Toast.makeText(requireContext(), R.string.toast_status_ok, Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (ApiException e) {
                postToUi(() -> {
                    setButtonsEnabled(true);
                    if (e.isUnauthorized()) {
                        Toast.makeText(requireContext(), e.getMessage(), Toast.LENGTH_LONG).show();
                        handleSessionInvalid();
                    } else if (userTriggered) {
                        Toast.makeText(requireContext(), e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Exception e) {
                postToUi(() -> {
                    setButtonsEnabled(true);
                    if (userTriggered) {
                        Toast.makeText(requireContext(), R.string.toast_network_error, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private void doLogout() {
        setButtonsEnabled(false);
        executor.execute(() -> {
            try {
                ApiClient.logout(requireContext());
            } catch (Exception ignored) {
                // 后端会话已失效时也允许本地退出
            }
            postToUi(this::handleSessionInvalid);
        });
    }

    private void handleSessionInvalid() {
        if (isAdded() && getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).handleSessionInvalid();
        }
    }

    private void postToUi(Runnable action) {
        if (!isAdded()) {
            return;
        }
        requireActivity().runOnUiThread(() -> {
            if (!isAdded() || isRemoving() || requireActivity().isFinishing()) {
                return;
            }
            action.run();
        });
    }

    private void setButtonsEnabled(boolean enabled) {
        btnRefresh.setEnabled(enabled);
        btnLogout.setEnabled(enabled);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (executor != null) {
            executor.shutdownNow();
        }
    }
}
