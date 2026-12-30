package com.practice.study.ui.mine;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.zxing.BarcodeFormat;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;
import com.practice.study.R;
import com.practice.study.common.utils.QrTicketUtils;
import com.practice.study.data.SessionManager;
import com.practice.study.network.ApiClient;
import com.practice.study.network.ApiException;
import com.practice.study.ui.main.MainActivity;

import org.json.JSONObject;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 我的：个人信息（含头像）、扫一扫（确认网页端登录）、登录设备管理、退出登录
 * 登录态在后台静默校验：接口返回过期时由 ApiClient 用 refreshToken 自动无感刷新并重试，
 * 只有被顶下线 / 被踢 / 刷新失败等不可恢复场景才会回到登录页
 * 扫码登录流程：扫码 → /api/app/auth/qr/scan 上报已扫描（网页端显示「已扫描，待确认」）
 * → 全屏确认页「确认登录 / 取消登录」→ /api/app/auth/qr/confirm（网页端自动登录）或 /api/app/auth/qr/cancel（网页端提示已取消）
 */
public class MineFragment extends Fragment {

    private SessionManager session;
    private ExecutorService executor;
    private Context appContext;
    private ImageView ivAvatar;
    private TextView tvAvatar;
    private TextView tvAccount;
    private TextView tvMeta;
    private View rowScan;
    private View rowDevices;
    private MaterialCardView cardResult;
    private TextView tvResult;
    private MaterialButton btnLogout;
    private Dialog confirmDialog;
    /** 已加载/正在加载的头像地址，避免重复请求同一张图片 */
    private String lastLoadedAvatar = "";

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
        ivAvatar = view.findViewById(R.id.iv_avatar);
        tvAvatar = view.findViewById(R.id.tv_avatar);
        tvAccount = view.findViewById(R.id.tv_account);
        tvMeta = view.findViewById(R.id.tv_meta);
        rowScan = view.findViewById(R.id.row_scan);
        rowDevices = view.findViewById(R.id.row_devices);
        cardResult = view.findViewById(R.id.card_result);
        tvResult = view.findViewById(R.id.tv_result);
        btnLogout = view.findViewById(R.id.btn_logout);

        rowScan.setOnClickListener(v -> startScan());
        rowDevices.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), SessionsActivity.class)));
        btnLogout.setOnClickListener(v -> doLogout());

        renderAccount();
    }

    @Override
    public void onResume() {
        super.onResume();
        // 每次回到「我的」都静默刷新资料，及时同步网页端刚修改的昵称 / 头像
        if (session != null) {
            refreshProfile();
        }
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
        tvAccount.setText(display);

        StringBuilder meta = new StringBuilder();
        meta.append("账号：").append(TextUtils.isEmpty(username) ? "-" : username);
        meta.append(" · 角色：").append(TextUtils.isEmpty(roleName) ? "-" : roleName);
        tvMeta.setText(meta.toString());

        applyAvatar();
    }

    /** 有头像时后台下载并圆形展示，未设置头像或加载失败时回退为首字母 */
    private void applyAvatar() {
        String display = displayName();
        tvAvatar.setText(display.substring(0, 1).toUpperCase(Locale.getDefault()));
        String avatar = session.getAvatar();
        if (TextUtils.isEmpty(avatar)) {
            lastLoadedAvatar = "";
            ivAvatar.setVisibility(View.GONE);
            tvAvatar.setVisibility(View.VISIBLE);
            return;
        }
        if (avatar.equals(lastLoadedAvatar) && ivAvatar.getVisibility() == View.VISIBLE) {
            return;
        }
        lastLoadedAvatar = avatar;
        executor.execute(() -> {
            try {
                Bitmap bitmap = ApiClient.fetchCircularBitmap(avatar);
                postToUi(() -> {
                    if (!avatar.equals(session.getAvatar())) {
                        return;
                    }
                    ivAvatar.setImageBitmap(bitmap);
                    ivAvatar.setVisibility(View.VISIBLE);
                    tvAvatar.setVisibility(View.GONE);
                });
            } catch (Exception ignored) {
                postToUi(() -> {
                    if (!avatar.equals(lastLoadedAvatar)) {
                        return;
                    }
                    lastLoadedAvatar = "";
                    ivAvatar.setVisibility(View.GONE);
                    tvAvatar.setVisibility(View.VISIBLE);
                });
            }
        });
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

    /** 第二步：全屏确认页让用户确认或取消（类似支付宝 / 淘宝扫码后的确认页） */
    private void showConfirmDialog(String ticket) {
        if (!isAdded() || getContext() == null) {
            return;
        }
        dismissConfirmDialog();
        Context context = requireContext();
        Dialog dialog = new Dialog(context, R.style.Theme_Study_FullScreenDialog);
        View content = LayoutInflater.from(context).inflate(R.layout.dialog_qr_confirm, null, false);
        dialog.setContentView(content);
        dialog.setCancelable(false);
        dialog.setCanceledOnTouchOutside(false);

        String nickname = displayName();
        String username = session.getUsername();
        String roleName = session.getRoleName();
        TextView tvDialogAvatar = content.findViewById(R.id.tv_dialog_avatar);
        ImageView ivDialogAvatar = content.findViewById(R.id.iv_dialog_avatar);
        TextView tvDialogName = content.findViewById(R.id.tv_dialog_name);
        TextView tvDialogAccount = content.findViewById(R.id.tv_dialog_account);
        tvDialogAvatar.setText(nickname.substring(0, 1).toUpperCase(Locale.getDefault()));
        tvDialogName.setText(nickname);
        tvDialogAccount.setText("账号：" + (TextUtils.isEmpty(username) ? "-" : username)
                + " · 角色：" + (TextUtils.isEmpty(roleName) ? "-" : roleName));
        String avatar = session.getAvatar();
        if (!TextUtils.isEmpty(avatar)) {
            executor.execute(() -> {
                try {
                    Bitmap bitmap = ApiClient.fetchCircularBitmap(avatar);
                    postToUi(() -> {
                        if (dialog.isShowing()) {
                            ivDialogAvatar.setImageBitmap(bitmap);
                            ivDialogAvatar.setVisibility(View.VISIBLE);
                            tvDialogAvatar.setVisibility(View.GONE);
                        }
                    });
                } catch (Exception ignored) {
                    // 加载失败时保留首字母兜底展示
                }
            });
        }

        content.findViewById(R.id.btn_qr_confirm).setOnClickListener(v -> {
            dialog.dismiss();
            confirmQr(ticket);
        });
        content.findViewById(R.id.btn_qr_cancel).setOnClickListener(v -> {
            dialog.dismiss();
            cancelQr(ticket);
        });

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowCompat.setDecorFitsSystemWindows(window, false);
            ViewCompat.setOnApplyWindowInsetsListener(content, (v, insets) -> {
                Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return insets;
            });
        }
        confirmDialog = dialog;
        dialog.show();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            ViewCompat.requestApplyInsets(content);
        }
    }

    private void dismissConfirmDialog() {
        if (confirmDialog != null) {
            try {
                if (confirmDialog.isShowing()) {
                    confirmDialog.dismiss();
                }
            } catch (Exception ignored) {
                // 弹窗已随页面销毁时忽略
            }
            confirmDialog = null;
        }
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

    /**
     * 静默校验登录态并刷新账号信息。
     * token 过期时 ApiClient 会用 refreshToken 自动无感刷新并重试，用户无感知；
     * 只有被顶下线 / 被踢 / 刷新失败等不可恢复场景才会回到登录页
     */
    private void refreshProfile() {
        if (!session.isLoggedIn()) {
            handleSessionInvalid();
            return;
        }
        executor.execute(() -> {
            try {
                JSONObject data = ApiClient.profile(appContext);
                if (data != null) {
                    session.saveLogin(
                            session.getToken(),
                            session.getRefreshToken(),
                            data.optString("username", session.getUsername()),
                            data.optString("nickname", session.getNickname()),
                            data.optString("roleName", session.getRoleName())
                    );
                    session.saveAvatar(data.optString("avatar", ""));
                }
                postToUi(this::renderAccount);
            } catch (ApiException e) {
                postToUi(() -> {
                    if (e.isUnauthorized()) {
                        handleUnauthorized(e.getMessage());
                    }
                });
            } catch (Exception ignored) {
                // 网络异常时不打扰用户，保持本地账号展示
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
        rowDevices.setEnabled(enabled);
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
        dismissConfirmDialog();
        if (executor != null) {
            executor.shutdownNow();
        }
    }
}
