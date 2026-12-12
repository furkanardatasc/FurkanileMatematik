package com.furkanilematematik.video;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

class JitsiTokensTest {

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void tokenIsSignedAndLimitedToOneRoom() {
        JitsiTokens tokens = new JitsiTokens(new JitsiConfig("meet.ornek.test", "furkanilematematik", "gizli-anahtar", "", "", ""), json);
        Instant now = Instant.parse("2026-12-10T10:00:00Z");

        String jwt = tokens.create(7L, "Ayşe Yılmaz", "ders-abc", true, now);
        String[] parts = jwt.split("\\.");

        assertThat(parts).hasSize(3);
        byte[] expected = JitsiTokens.sign(parts[0] + "." + parts[1], "gizli-anahtar");
        assertThat(Base64.getUrlDecoder().decode(parts[2])).isEqualTo(expected);

        JsonNode header = json.readTree(new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8));
        JsonNode payload = json.readTree(new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8));
        assertThat(header.get("alg").asString()).isEqualTo("HS256");
        assertThat(payload.get("room").asString()).isEqualTo("ders-abc");
        assertThat(payload.get("aud").asString()).isEqualTo("furkanilematematik");
        assertThat(payload.get("iss").asString()).isEqualTo("furkanilematematik");
        assertThat(payload.get("exp").asLong()).isEqualTo(now.plus(JitsiTokens.VALIDITY).getEpochSecond());
        assertThat(payload.at("/context/user/name").asString()).isEqualTo("Ayşe Yılmaz");
        assertThat(payload.at("/context/user/moderator").asBoolean()).isTrue();
    }

    @Test
    void noTokenWithoutSecret() {
        JitsiTokens tokens = new JitsiTokens(new JitsiConfig("meet.jit.si", "furkanilematematik", "", "", "", ""), json);
        assertThat(tokens.create(1L, "Ad", "oda", false, Instant.now())).isNull();
    }

    @Test
    void jaasTokenIsRs256WithKidAndPaidFeaturesOff() throws Exception {
        java.security.KeyPairGenerator generator = java.security.KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        java.security.KeyPair pair = generator.generateKeyPair();
        String privateKey = Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded());
        JitsiConfig config = new JitsiConfig("", "x", "", "vpaas-magic-cookie-abc", "vpaas-magic-cookie-abc/k1", privateKey);
        String jwt = new JitsiTokens(config, json).create(7L, "Ayşe", "ders-abc", false, Instant.now());
        String[] parts = jwt.split("\\.");

        java.security.Signature verifier = java.security.Signature.getInstance("SHA256withRSA");
        verifier.initVerify(pair.getPublic());
        verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.UTF_8));
        assertThat(verifier.verify(Base64.getUrlDecoder().decode(parts[2]))).isTrue();

        JsonNode header = json.readTree(new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8));
        JsonNode payload = json.readTree(new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8));
        assertThat(header.get("kid").asString()).isEqualTo("vpaas-magic-cookie-abc/k1");
        assertThat(payload.get("sub").asString()).isEqualTo("vpaas-magic-cookie-abc");
        assertThat(payload.at("/context/features/recording").asString()).isEqualTo("false");
        assertThat(config.roomName("ders-abc")).isEqualTo("vpaas-magic-cookie-abc/ders-abc");
        assertThat(config.getScriptUrl()).isEqualTo("https://8x8.vc/vpaas-magic-cookie-abc/external_api.js");
    }
}
