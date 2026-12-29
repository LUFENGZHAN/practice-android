package com.practice.study.ui;

import android.os.Bundle;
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
import com.google.zxing.BarcodeFormat;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;
import com.practice.study.MainActivity;
import com.practice.study.R;
import com.practice.study.net.ApiClient;
import com.practice.study.net.ApiException;
import com.practice.study.util.QrTicketUtils;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 首页：扫码确认网页端登录
 * 流程：Web 端生成二维码（practice://qr-login?ticket=xxx）→ App 扫码解析 ticket
 * → 携带 App 自身 token 调用 /auth/qr/confirm → Web 端轮询到 CONFIRMED 后自动登录
 */
public class HomeFragment extends Fragment {

    private MaterialButton btnScan;
    private TextView tvResult;
    private ExecutorService executor;

    private final ActivityResultLauncher<ScanOptions> scanLauncher =
            registerForActivityResult(new ScanContract(), result -> {
                if (result == null || result.getContents() == null) {
                    if (tvResult != null) {
                        tvResult.setText(R.string.toast_scan_canceled);
                    }
                    return;
                }
                handleScanResult(result.getContents());
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        executor = Executors.newSingleThreadExecutor();
        btnScan = view.findViewById(R.id.btn_scan);
        tvResult = view.findViewById(R.id.tv_result);
        btnScan.setOnClickListener(v -> startScan());
    }

    private void startScan() {
        ScanOptions options = new ScanOptions();
        options.setDesiredBarcodeFormats(BarcodeFormat.QR_CODE.toString());
        options.setPrompt(getString(R.string.main_scan_prompt));
        options.setBeepEnabled(false);
        options.setOrientationLocked(true);
        scanLauncher.launch(options);
    }

    private void handleScanResult(String content) {
        String ticket = QrTicketUtils.extractTicket(content);
        if (ticket == null) {
            tvResult.setText(getString(R.string.toast_invalid_qr) + "：\n" + content);
            Toast.makeText(requireContext(), R.string.toast_invalid_qr, Toast.LENGTH_SHORT).show();
            return;
        }
        tvResult.setText(R.string.home_confirming);
        btnScan.setEnabled(false);
        executor.execute(() -> {
            try {
                ApiClient.confirmQrLogin(requireContext(), ticket);
                postToUi(() -> {
                    btnScan.setEnabled(true);
                    tvResult.setText(R.string.home_confirm_success);
                    Toast.makeText(requireContext(), R.string.toast_confirm_success, Toast.LENGTH_SHORT).show();
                });
            } catch (ApiException e) {
                postToUi(() -> {
                    btnScan.setEnabled(true);
                    if (e.isUnauthorized()) {
                        Toast.makeText(requireContext(), e.getMessage(), Toast.LENGTH_LONG).show();
                        handleSessionInvalid();
                    } else {
                        tvResult.setText(getString(R.string.home_confirm_failed, e.getMessage()));
                        Toast.makeText(requireContext(), e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Exception e) {
                postToUi(() -> {
                    btnScan.setEnabled(true);
                    tvResult.setText(R.string.toast_network_error);
                    Toast.makeText(requireContext(), R.string.toast_network_error, Toast.LENGTH_SHORT).show();
                });
            }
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

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (executor != null) {
            executor.shutdownNow();
        }
    }
}
