package com.slotflow.common.constant;

public final class RedisKeys {

    public static final String BLACKLIST = "blacklist";

    private RedisKeys() {
    }

    public static String eventStock(long eventId) {
        return "event:" + eventId + ":stock";
    }

    public static String eventUsers(long eventId) {
        return "event:" + eventId + ":users";
    }

    public static String loginToken(String token) {
        return "login:token:" + token;
    }

    public static String loginFail(String studentNo) {
        return "login:fail:" + studentNo;
    }
}
