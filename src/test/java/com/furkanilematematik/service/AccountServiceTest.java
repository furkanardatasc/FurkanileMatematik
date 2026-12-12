package com.furkanilematematik.service;

import com.furkanilematematik.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AccountServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final AccountService service = new AccountService(users, mock(PasswordEncoder.class),
            mock(NotificationService.class));

    @Test
    void usernameIsBuiltFromTurkishName() {
        when(users.existsByEmail(anyString())).thenReturn(false);
        assertThat(service.uniqueUsername("Ayşe Nur Yılmaz")).isEqualTo("ayse.yilmaz");
        assertThat(service.uniqueUsername("İsmail Çağrı Öztürk")).isEqualTo("ismail.ozturk");
        assertThat(service.uniqueUsername("Şule")).isEqualTo("sule");
    }

    @Test
    void takenUsernameGetsANumber() {
        Set<String> taken = Set.of("ali.kaya", "ali.kaya2");
        when(users.existsByEmail(anyString())).thenAnswer(i -> taken.contains(i.getArgument(0, String.class)));
        assertThat(service.uniqueUsername("Ali Kaya")).isEqualTo("ali.kaya3");
    }

    @Test
    void typedUsernameIsNormalizedAndChecked() {
        assertThat(AccountService.normalizeUsername("  Gül.Çiçek ")).isEqualTo("gul.cicek");
        assertThatThrownBy(() -> AccountService.normalizeUsername("ab")).isInstanceOf(BusinessException.class);
        // @ kabul edilmez: kullanıcı adı e-postalarla karışmasın
        assertThatThrownBy(() -> AccountService.normalizeUsername("a@b.com")).isInstanceOf(BusinessException.class);
    }

    @Test
    void temporaryPasswordIsReadable() {
        String password = AccountService.temporaryPassword();
        assertThat(password).matches("[a-hj-km-np-z2-9]{4}-[a-hj-km-np-z2-9]{4}");
        assertThat(password).hasSizeGreaterThanOrEqualTo(AccountService.MIN_PASSWORD);
    }
}
