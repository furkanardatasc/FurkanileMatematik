package com.furkanilematematik.service;

import com.furkanilematematik.domain.Payment;
import com.furkanilematematik.domain.User;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentServiceTest {

    @Test
    void ibanIsNormalizedAndChecked() {
        assertThat(PaymentService.normalizeIban(" tr33 0006 1005 1978 6457 8413 26 ")).isEqualTo("TR330006100519786457841326");
        assertThat(PaymentService.normalizeIban("  ")).isNull();
        // son hane değişince kontrol hanesi tutmaz
        assertThatThrownBy(() -> PaymentService.normalizeIban("TR330006100519786457841327"))
                .isInstanceOf(BusinessException.class);
        // TR IBAN 26 karakter olmalı
        assertThatThrownBy(() -> PaymentService.normalizeIban("TR3300061005197864578413"))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void ibanLabelIsGroupedByFour() {
        User teacher = new User();
        teacher.setIban("TR330006100519786457841326");
        assertThat(teacher.getIbanLabel()).isEqualTo("TR33 0006 1005 1978 6457 8413 26");
    }

    @Test
    void pendingAndRejectedReportsDoNotChangeBalance() {
        User teacher = user(1L);
        User student = user(2L);
        User parent = user(3L);
        LocalDate today = LocalDate.now();
        Payment confirmed = new Payment(teacher, student, new BigDecimal("500"), today, null);
        Payment pending = Payment.reported(teacher, student, parent, new BigDecimal("250"), today,
                Payment.Method.TRANSFER, null, null);
        Payment rejected = Payment.reported(teacher, student, parent, new BigDecimal("1000"), today,
                Payment.Method.CASH, null, null);
        rejected.reject("Ulaşmadı");

        LessonAccount account = new LessonAccount(teacher, student, null, List.of(), List.of(confirmed, pending, rejected));

        assertThat(account.getPaid()).isEqualByComparingTo("500");
        assertThat(account.getPendingPayments()).containsExactly(pending);
        assertThat(account.getPendingTotal()).isEqualByComparingTo("250");
        assertThat(account.getPayments()).containsExactly(confirmed, rejected);

        pending.confirm();
        assertThat(account.getPaid()).isEqualByComparingTo("750");
        assertThat(account.getPendingPayments()).isEmpty();
    }

    private static User user(Long id) {
        User user = new User();
        ReflectionTestUtils.setField(user, "id", id);
        user.setFullName("Kullanıcı " + id);
        return user;
    }
}
