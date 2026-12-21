package io.github.yashringe.releasenotes.webhook;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SignatureVerifierTest {

    // Test vector from GitHub's "Validating webhook deliveries" documentation.
    private static final String SECRET = "It's a Secret to Everybody";
    private static final byte[] PAYLOAD = "Hello, World!".getBytes(StandardCharsets.UTF_8);
    private static final String EXPECTED =
            "sha256=757107ea0eb2509fc211221cce984b8a37570b6d7586c22c46f4379c8b043e17";

    private final SignatureVerifier verifier = new SignatureVerifier(SECRET);

    @Test
    void matchesGitHubDocumentationExample() {
        assertThat(verifier.signatureFor(PAYLOAD)).isEqualTo(EXPECTED);
        assertThat(verifier.isValid(PAYLOAD, EXPECTED)).isTrue();
    }

    @Test
    void acceptsUppercaseHex() {
        String upper = "sha256=" + EXPECTED.substring("sha256=".length()).toUpperCase();
        assertThat(verifier.isValid(PAYLOAD, upper)).isTrue();
    }

    @Test
    void rejectsChangedPayload() {
        byte[] tampered = "Hello, World?".getBytes(StandardCharsets.UTF_8);
        assertThat(verifier.isValid(tampered, EXPECTED)).isFalse();
    }

    @Test
    void rejectsWrongSecret() {
        assertThat(new SignatureVerifier("another secret").isValid(PAYLOAD, EXPECTED)).isFalse();
    }

    @Test
    void rejectsMissingOrMalformedHeaders() {
        assertThat(verifier.isValid(PAYLOAD, null)).isFalse();
        assertThat(verifier.isValid(PAYLOAD, "")).isFalse();
        assertThat(verifier.isValid(PAYLOAD, "sha1=abc")).isFalse();
        assertThat(verifier.isValid(PAYLOAD, "sha256=not-hex")).isFalse();
        assertThat(verifier.isValid(PAYLOAD, "sha256=abcd")).isFalse();
        assertThat(verifier.isValid(null, EXPECTED)).isFalse();
    }

    @Test
    void refusesEmptySecret() {
        assertThatThrownBy(() -> new SignatureVerifier(" ")).isInstanceOf(IllegalArgumentException.class);
    }
}
