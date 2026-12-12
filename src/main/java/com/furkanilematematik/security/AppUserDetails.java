package com.furkanilematematik.security;

import com.furkanilematematik.domain.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Oturumda tutulan kullanıcı. Güncel bilgiler için her istekte veritabanından id ile okunur. */
public class AppUserDetails implements UserDetails {

    private final Long id;
    private final String email;
    private final String passwordHash;
    private final List<GrantedAuthority> authorities;
    private final boolean enabled;

    public AppUserDetails(User user) {
        this.id = user.getId();
        this.email = user.getEmail();
        this.passwordHash = user.getPasswordHash();
        this.authorities = authoritiesFor(user);
        this.enabled = !user.isDisabled();
    }

    static List<GrantedAuthority> authoritiesFor(User user) {
        List<GrantedAuthority> result = new ArrayList<>();
        if (user.isStudent()) {
            result.add(new SimpleGrantedAuthority("ROLE_STUDENT"));
        } else if (user.isParent()) {
            result.add(new SimpleGrantedAuthority("ROLE_PARENT"));
        } else if (user.isPending()) {
            result.add(new SimpleGrantedAuthority("ROLE_PENDING_TEACHER"));
        } else {
            result.add(new SimpleGrantedAuthority("ROLE_TEACHER"));
            if (user.isAdmin()) {
                result.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
            }
        }
        return result;
    }

    /** Hesap durumu değişti mi (ör. öğretmen onaylandı)? */
    public boolean isStale(User current) {
        return !authorities.equals(authoritiesFor(current));
    }

    public Long getId() {
        return id;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    /** Dondurulan hesap giriş yapamaz. */
    @Override
    public boolean isEnabled() {
        return enabled;
    }
}
