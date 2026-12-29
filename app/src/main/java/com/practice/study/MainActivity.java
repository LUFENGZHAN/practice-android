package com.practice.study;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.practice.study.data.SessionManager;
import com.practice.study.net.KickSocketManager;
import com.practice.study.ui.HomeFragment;
import com.practice.study.ui.MineFragment;
import com.practice.study.ui.PlaceholderFragment;

/**
 * 主框架：悬浮胶囊式底部导航（首页 / 模型 / 房间 / 我的）承载各功能页
 */
public class MainActivity extends AppCompatActivity {

    private static final String TAG_HOME = "home";
    private static final String TAG_MODEL = "model";
    private static final String TAG_ROOM = "room";
    private static final String TAG_MINE = "mine";

    private BottomNavigationView bottomNav;
    private String currentTag;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        applyInsets();

        bottomNav = findViewById(R.id.bottom_nav);
        bottomNav.setOnItemSelectedListener(item -> {
            switchTo(item.getItemId());
            return true;
        });
        if (savedInstanceState == null) {
            bottomNav.setSelectedItemId(R.id.nav_home);
        }
        // 保持强制下线 WebSocket 长连接：被其他设备下线时立即强制退出登录
        KickSocketManager.get().connect(getApplicationContext());
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 保底：若后台收到强制下线通知并已清空登录态（未能直接拉起登录页），回到前台时立即回到登录页
        if (!SessionManager.get(this).isLoggedIn()) {
            handleSessionInvalid();
            return;
        }
        KickSocketManager.get().connect(getApplicationContext());
    }

    /** 供 Fragment 内部切换底部 Tab（如首页快捷入口跳转模型 / 房间） */
    public void selectTab(int itemId) {
        if (bottomNav != null) {
            bottomNav.setSelectedItemId(itemId);
        }
    }

    private void switchTo(int itemId) {
        String tag;
        Fragment fragment;
        if (itemId == R.id.nav_model) {
            tag = TAG_MODEL;
            fragment = PlaceholderFragment.newInstance(
                    getString(R.string.model_title), getString(R.string.model_placeholder), R.drawable.ic_model);
        } else if (itemId == R.id.nav_room) {
            tag = TAG_ROOM;
            fragment = PlaceholderFragment.newInstance(
                    getString(R.string.room_title), getString(R.string.room_placeholder), R.drawable.ic_room);
        } else if (itemId == R.id.nav_mine) {
            tag = TAG_MINE;
            fragment = new MineFragment();
        } else {
            tag = TAG_HOME;
            fragment = new HomeFragment();
        }
        if (tag.equals(currentTag)) {
            return;
        }
        currentTag = tag;
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, fragment, tag)
                .commit();
    }

    /** 登录失效（被顶下线 / 退出登录 / 账号禁用）统一处理：清理本地登录态并回到登录页 */
    public void handleSessionInvalid() {
        KickSocketManager.get().stop();
        SessionManager.get(this).clearLogin();
        Intent intent = new Intent(this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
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
}
