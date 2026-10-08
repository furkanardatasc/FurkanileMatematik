package com.furkanilematematik.domain;

public enum NotificationType {
    NEW_QUESTION("📷"),
    QUESTION_REPLY("💬"),
    AI_READY("🤖"),
    PRACTICE_ADDED("✏️"),
    REVIEW_DUE("🔁"),
    LESSON_REQUEST("🗓️"),
    LESSON_APPROVED("✅"),
    LESSON_REJECTED("❌"),
    LESSON_ASSIGNED("🗓️"),
    LESSON_CANCELLED("🚫"),
    LESSON_MOVED("↪️"),
    LESSON_ENDED("🏁"),
    ACCOUNT_APPROVED("🎉");

    private final String icon;

    NotificationType(String icon) {
        this.icon = icon;
    }

    public String getIcon() {
        return icon;
    }
}
