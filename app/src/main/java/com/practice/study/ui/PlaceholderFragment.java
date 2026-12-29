package com.practice.study.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.practice.study.R;
import com.practice.study.Scene3DActivity;

/** 占位页：模型、房间等暂未实现的功能页共用，提供 3D 操作页（横屏）入口 */
public class PlaceholderFragment extends Fragment {

    private static final String ARG_TITLE = "title";
    private static final String ARG_DESC = "desc";

    public static PlaceholderFragment newInstance(String title, String desc) {
        PlaceholderFragment fragment = new PlaceholderFragment();
        Bundle args = new Bundle();
        args.putString(ARG_TITLE, title);
        args.putString(ARG_DESC, desc);
        fragment.setArguments(args);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_placeholder, container, false);
        TextView tvTitle = view.findViewById(R.id.tv_page_title);
        TextView tvDesc = view.findViewById(R.id.tv_page_desc);
        MaterialButton btnOpen3d = view.findViewById(R.id.btn_open_3d);
        Bundle args = getArguments();
        if (args != null) {
            tvTitle.setText(args.getString(ARG_TITLE, ""));
            tvDesc.setText(args.getString(ARG_DESC, ""));
        }
        btnOpen3d.setOnClickListener(v -> startActivity(new Intent(requireContext(), Scene3DActivity.class)));
        return view;
    }
}
