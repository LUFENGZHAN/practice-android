package com.practice.study.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.zxing.BarcodeFormat;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;
import com.practice.study.MainActivity;
import com.practice.study.R;
import com.practice.study.data.SessionManager;
import com.practice.study.net.ApiClient;
import com.practice.study.net.ApiException;
import com.practice.study.util.QrTicketUtils;

import org.json.JSONObject;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 我的：个人信息、扫一扫（确认网页端登录）、刷新登录状态、退出登录
 * 扫码登录流程：扫码 → /auth/qr/scan 上报已扫描（网页端显示「已扫描，待确认」）
 * → App 弹窗确认 /auth/qr/confirm（网页端自动登录）或取消 /auth/qr/cancel（网页端提示已取消）
 */
public class MineFragment extends Fragment {

    private SessionManager session;
    private ExecutorService executor;
    private Context appContext;
    private TextView tvAvatar;
    private TextView tvAccount;
    private TextView tvMeta;
    private View rowScan;
    private View rowRefresh;
    private MaterialCardView cardResult;
    private TextView tvResult;
    private MaterialButton btnLogout;

    private final ActivityResultLauncher<ScanOptions> scanLauncher =
            registerForActivityResult(new ScanContract(), result -> {
                if (result == null || result.getContents() == null) {
                    if (isAdded()) {
                        Toast.makeText(requireContext(), R.string.toast_scan_canceled, Toast.LENGTH_SHORT).show();
                    }
                    return;
                }
                String ticket = QrTicketUtils.extractTicket(result.getContents());
                if (ticket == null) {
                    showResult(getString(R.string.qr_status_invalid) + "：" + result.getContents());
                    Toast.makeText(requireContext(), R.string.qr_status_invalid, Toast.LENGTH_SHORT).show();
                    return;
                }
                reportScanned(ticket);
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_mine, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        appContext = requireContext().getApplicationContext();
        session = SessionManager.get(appContext);
        executor = Executors.newSingleThreadExecutor();
        tvAvatar = view.findViewById(R.id.tv_avatar);
        tvAccount = view.findViewById(R.id.tv_account);
        tvMeta = view.findViewById(R.id.tv_meta);
        rowScan = view.findViewById(R.id.row_scan);
        rowRefresh = view.findViewById(R.id.row_refresh);
        cardResult = view.findViewById(R.id.card_result);
        tvResult = view.findViewById(R.id.tv_result);
        btnLogout = view.findViewById(R.id.btn_logout);

        rowScan.setOnClickListener(v -> startScan());
        rowRefresh.setOnClickListener(v -> refreshProfile(true));
        btnLogout.setOnClickListener(v -> doLogout());

        renderAccount();
        refreshProfile(false);
    }

    // ---------------- 账号展示 ----------------

    private String displayName() {
        String nickname = session.getNickname();
        String username = session.getUsername();
        if (!TextUtils.isEmpty(nickname)) {
            return nickname;
        }
        return TextUtils.isEmpty(username) ? "未登录" : username;
    }

    private void renderAccount() {
        String username = session.getUsername();
        String roleName = session.getRoleName();
        String display = displayName();
        tvAvatar.setText(display.substring(0, 1).toUpperCase(Locale.getDefault()));
        tvAccount.setText(display);

        StringBuilder meta = new StringBuilder();
        meta.append("账号：").append(TextUtils.isEmpty(username) ? "-" : username);
        meta.append(" · 角色：").append(TextUtils.isEmpty(roleName) ? "-" : roleName);
        tvMeta.setText(meta.toString());
    }

    // ---------------- 扫一扫确认网页端登录 ----------------

    private void startScan() {
        ScanOptions options = new ScanOptions();
        options.setDesiredBarcodeFormats(BarcodeFormat.QR_CODE.toString());
        options.setPrompt(getString(R.string.qr_scan_prompt));
        options.setBeepEnabled(false);
        options.setOrientationLocked(true);
        scanLauncher.launch(options);
    }

    /** 第一步：上报已扫描，网页端随即显示「已扫描，请在手机上确认」 */
    private void reportScanned(String ticket) {
        showResult(getString(R.string.qr_status_scanning));
        setActionsEnabled(false);
        executor.execute(() -> {
            try {
                ApiClient.reportQrScanned(appContext, ticket);
                postToUi(() -> {
                    setActionsEnabled(true);
                    showResult(getString(R.string.qr_status_scanned));
                    showConfirmDialog(ticket);
                });
            } catch (ApiException e) {
                postToUi(() -> {
                    setActionsEnabled(true);
                    if (e.isUnauthorized()) {
                        handleUnauthorized(e.getMessage());
                    } else {
                        showResult(getString(R.string.qr_status_failed, e.getMessage()));
                        Toast.makeText(requireContext(), e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Exception e) {
                postToUi(() -> {
                    setActionsEnabled(true);
                    showResult(getString(R.string.toast_network_error));
                    Toast.makeText(requireContext(), R.string.toast_network_error, Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    /** 第二步：弹窗让用户确认或取消（类似支付宝 / 淘宝扫码后的确认页） */
    private void showConfirmDialog(String ticket) {
        if (!isAdded() || getContext() == null) {
            return;
        }
        String nickname = displayName();
        String username = session.getUsername();
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.qr_confirm_title)
                .setMessage(getString(R.string.qr_confirm_message, nickname, username))
                .setCancelable(false)
                .setPositiveButton(R.string.qr_confirm_ok, (dialog, which) -> confirmQr(ticket))
                .setNegativeButton(R.string.qr_confirm_cancel, (dialog, which) -> cancelQr(ticket))
                .show();
    }

    private void confirmQr(String ticket) {
        showResult(getString(R.string.qr_status_confirming));
        setActionsEnabled(false);
        executor.execute(() -> {
            try {
                ApiClient.confirmQrLogin(appContext, ticket);
                postToUi(() -> {
                    setActionsEnabled(true);
                    showResult(getString(R.string.qr_status_confirmed));
                    Toast.makeText(requireContext(), R.string.toast_confirm_success, Toast.LENGTH_SHORT).show();
                });
            } catch (ApiException e) {
                postToUi(() -> {
                    setActionsEnabled(true);
                    if (e.isUnauthorized()) {
                        handleUnauthorized(e.getMessage());
                    } else {
                        showResult(getString(R.string.qr_status_failed, e.getMessage()));
                        Toast.makeText(requireContext(), e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Exception e) {
                postToUi(() -> {
                    setActionsEnabled(true);
                    showResult(getString(R.string.toast_network_error));
                    Toast.makeText(requireContext(), R.string.toast_network_error, Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void cancelQr(String ticket) {
        showResult(getString(R.string.qr_status_canceled));
        executor.execute(() -> {
            try {
                ApiClient.cancelQrLogin(appContext, ticket);
            } catch (Exception ignored) {
                // 取消失败不影响本地状态展示，网页端最终会因过期失效
            }
            postToUi(() -> {
                if (isAdded()) {
                    Toast.makeText(requireContext(), R.string.qr_status_canceled, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    // ---------------- 登录态 / 退出 ----------------

    /** 拉取 /auth/profile 校验登录态并刷新账号信息；401 表示被顶下线或登录过期 */
    private void refreshProfile(boolean userTriggered) {
        if (!session.isLoggedIn()) {
            handleSessionInvalid();
            return;
        }
        if (userTriggered) {
            setActionsEnabled(false);
        }
        executor.execute(() -> {
            try {
                JSONObject data = ApiClient.profile(appContext);
                if (data != null) {
                    session.saveLogin(
                            session.getToken(),
                            data.optString("username", session.getUsername()),
                            data.optString("nickname", session.getNickname()),
                            data.optString("roleName", session.getRoleName())
                    );
                }
                postToUi(() -> {
                    setActionsEnabled(true);
                    renderAccount();
                    if (userTriggered) {
                        Toast.makeText(requireContext(), R.string.toast_status_ok, Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (ApiException e) {
                postToUi(() -> {
                    setActionsEnabled(true);
                    if (e.isUnauthorized()) {
                        handleUnauthorized(e.getMessage());
                    } else if (userTriggered) {
                        Toast.makeText(requireContext(), e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Exception e) {
                postToUi(() -> {
                    setActionsEnabled(true);
                    if (userTriggered) {
                        Toast.makeText(requireContext(), R.string.toast_network_error, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private void doLogout() {
        setActionsEnabled(false);
        executor.execute(() -> {
            try {
                ApiClient.logout(appContext);
            } catch (Exception ignored) {
                // 后端会话已失效时也允许本地退出
            }
            postToUi(this::handleSessionInvalid);
        });
    }

    private void handleUnauthorized(String message) {
        if (isAdded()) {
            Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
        }
        handleSessionInvalid();
    }

    private void handleSessionInvalid() {
        if (isAdded() && getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).handleSessionInvalid();
        }
    }

    // ---------------- UI 辅助 ----------------

    private void showResult(String text) {
        if (cardResult != null && tvResult != null) {
            cardResult.setVisibility(View.VISIBLE);
            tvResult.setText(text);
        }
    }

    private void setActionsEnabled(boolean enabled) {
        rowScan.setEnabled(enabled);
        rowRefresh.setEnabled(enabled);
        btnLogout.setEnabled(enabled);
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

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (executor != null) {
            executor.shutdownNow();
        }
    }
}
