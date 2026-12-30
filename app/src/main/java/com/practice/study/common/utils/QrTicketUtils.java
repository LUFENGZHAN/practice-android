package com.practice.study.common.utils;

import android.net.Uri;

/** 解析网页登录二维码内容：practice://qr-login?ticket=xxx，兼容纯 32 位十六进制 ticket */
public final class QrTicketUtils {

    private static final String QR_SCHEME = "practice";
    private static final String QR_HOST = "qr-login";
    private static final String TICKET_PATTERN = "^[0-9a-fA-F]{32}$";

    private QrTicketUtils() {
    }

    public static String extractTicket(String content) {
        if (content == null) {
            return null;
        }
        String text = content.trim();
        if (text.regionMatches(true, 0, QR_SCHEME + "://", 0, QR_SCHEME.length() + 3)) {
            Uri uri = Uri.parse(text);
            if (!QR_HOST.equalsIgnoreCase(uri.getHost())) {
                return null;
            }
            String ticket = uri.getQueryParameter("ticket");
            return ticket != null && ticket.matches(TICKET_PATTERN) ? ticket.toLowerCase() : null;
        }
        return text.matches(TICKET_PATTERN) ? text.toLowerCase() : null;
    }
}
