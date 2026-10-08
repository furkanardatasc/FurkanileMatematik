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
    ACCOUNT_APPROVED("🎉"),
    CONSENT_GIVEN("🤝"),
    LESSON_NOTE("📝"),
    PARENT_MESSAGE("✉️"),
    PAYMENT_RECORDED("💰"),
    WEEKLY_SUMMARY("📊");

    private final String icon;

    NotificationType(String icon) {
        this.icon = icon;
    }

    public String getIcon() {
        return icon;
    }
}
