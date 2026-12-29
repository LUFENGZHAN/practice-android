package com.practice.study.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.practice.study.R;

/**
 * 开发中占位页：模型、房间等暂未开放的功能页共用（仅展示开发中提示，不提供 3D 入口）
 */
public class PlaceholderFragment extends Fragment {

    private static final String ARG_TITLE = "title";
    private static final String ARG_DESC = "desc";
    private static final String ARG_ICON = "icon";

    public static PlaceholderFragment newInstance(String title, String desc, @DrawableRes int iconRes) {
        PlaceholderFragment fragment = new PlaceholderFragment();
        Bundle args = new Bundle();
        args.putString(ARG_TITLE, title);
        args.putString(ARG_DESC, desc);
        args.putInt(ARG_ICON, iconRes);
        fragment.setArguments(args);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_placeholder, container, false);
        ImageView ivIcon = view.findViewById(R.id.iv_page_icon);
        TextView tvTitle = view.findViewById(R.id.tv_page_title);
        TextView tvDesc = view.findViewById(R.id.tv_page_desc);
        Bundle args = getArguments();
        if (args != null) {
            tvTitle.setText(args.getString(ARG_TITLE, ""));
            tvDesc.setText(args.getString(ARG_DESC, ""));
            int iconRes = args.getInt(ARG_ICON, 0);
            if (iconRes != 0) {
                ivIcon.setImageResource(iconRes);
            }
        }
        return view;
    }
}
