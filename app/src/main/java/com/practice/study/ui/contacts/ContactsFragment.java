package com.practice.study.ui.contacts;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.practice.study.R;

/**
 * 通讯录：暂未开放，统一展示开发中占位
 */
public class ContactsFragment extends Fragment {

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_placeholder, container, false);
        ImageView ivIcon = view.findViewById(R.id.iv_page_icon);
        TextView tvTitle = view.findViewById(R.id.tv_page_title);
        TextView tvDesc = view.findViewById(R.id.tv_page_desc);
        ivIcon.setImageResource(R.drawable.ic_contacts);
        tvTitle.setText(R.string.contacts_title);
        tvDesc.setText(R.string.contacts_placeholder);
        return view;
    }
}
