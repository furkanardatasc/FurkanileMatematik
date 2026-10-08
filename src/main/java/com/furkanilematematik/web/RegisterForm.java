package com.furkanilematematik.web;

import com.furkanilematematik.domain.Role;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class RegisterForm {

    @NotBlank(message = "Adını ve soyadını yaz.")
    @Size(max = 100, message = "En fazla 100 karakter.")
    private String fullName;

    @NotBlank(message = "E-posta adresini yaz.")
    @Email(message = "Geçerli bir e-posta adresi yaz.")
    @Size(max = 255)
    private String email;

    @NotBlank(message = "Bir şifre belirle.")
    @Size(min = 8, max = 72, message = "Şifre en az 8 karakter olmalı.")
    private String password;

    @NotNull(message = "Öğretmen mi öğrenci mi olduğunu seç.")
    private Role role = Role.STUDENT;

    private Integer gradeLevel;

    @Size(max = 12)
    private String inviteCode;

    @AssertTrue(message = "Devam etmek için aydınlatma metnini onaylamalısın.")
    private boolean privacyAccepted;

    /** Öğrenci: 18 yaşında ya da büyük (veli onayı gerekmez). */
    private boolean adult;

    /** Veli: çocuğun veli davet kodu. */
    @Size(max = 12)
    private String parentCode;

    /** Veli: çocuğun verilerinin işlenmesine ve yapay zeka için yurt dışına aktarımına onay. */
    private boolean parentConsent;

    public boolean isAdult() {
        return adult;
    }

    public void setAdult(boolean adult) {
        this.adult = adult;
    }

    public String getParentCode() {
        return parentCode;
    }

    public void setParentCode(String parentCode) {
        this.parentCode = parentCode;
    }

    public boolean isParentConsent() {
        return parentConsent;
    }

    public void setParentConsent(boolean parentConsent) {
        this.parentConsent = parentConsent;
    }

    public boolean isPrivacyAccepted() {
        return privacyAccepted;
    }

    public void setPrivacyAccepted(boolean privacyAccepted) {
        this.privacyAccepted = privacyAccepted;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public Integer getGradeLevel() {
        return gradeLevel;
    }

    public void setGradeLevel(Integer gradeLevel) {
        this.gradeLevel = gradeLevel;
    }

    public String getInviteCode() {
        return inviteCode;
    }

    public void setInviteCode(String inviteCode) {
        this.inviteCode = inviteCode;
    }
}
