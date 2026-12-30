package com.practice.study.ui.home;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.practice.study.R;
import com.practice.study.data.SessionManager;
import com.practice.study.ui.main.MainActivity;

/**
 * 首页：品牌问候卡 + 快捷入口（发现 / 通讯录）
 * 扫码确认网页端登录的入口放在「我的」页（类似支付宝 / 淘宝的扫一扫）
 */
public class HomeFragment extends Fragment {

    private TextView tvGreeting;
    private TextView tvRoleChip;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        tvGreeting = view.findViewById(R.id.tv_greeting);
        tvRoleChip = view.findViewById(R.id.tv_role_chip);

        view.findViewById(R.id.card_discover).setOnClickListener(v -> openTab(R.id.nav_discover));
        view.findViewById(R.id.card_contacts).setOnClickListener(v -> openTab(R.id.nav_contacts));
        renderHeader();
    }

    @Override
    public void onResume() {
        super.onResume();
        renderHeader();
    }

    private void renderHeader() {
        if (getContext() == null) {
            return;
        }
        SessionManager session = SessionManager.get(requireContext());
        String nickname = session.getNickname();
        String username = session.getUsername();
        String display = TextUtils.isEmpty(nickname) ? (TextUtils.isEmpty(username) ? "朋友" : username) : nickname;
        tvGreeting.setText(getString(R.string.home_greeting, display));
        String roleName = session.getRoleName();
        tvRoleChip.setText(TextUtils.isEmpty(roleName) ? "普通用户" : roleName);
    }

    private void openTab(int itemId) {
        if (isAdded() && getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).selectTab(itemId);
        }
    }
}
