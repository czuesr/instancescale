package com.instancescale.file.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FilePolicyTest {

    private final FilePolicyProperties policy = new FilePolicyProperties();

    @Test
    void acceptsPlainTextMatchingExtension() {
        assertThatCode(() -> FilePolicy.assertAllowed(policy, "upload.txt", "text/plain"))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsContentTypeThatDoesNotMatchExtension() {
        assertThatThrownBy(() -> FilePolicy.assertAllowed(policy, "upload.txt", "image/jpeg"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not match");
    }

    @Test
    void octetStreamFallsBackToExtension() {
        assertThatCode(() -> FilePolicy.assertAllowed(policy, "upload.txt", "application/octet-stream"))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsJavascriptDeclaredOnTextFile() {
        assertThatThrownBy(() -> FilePolicy.assertAllowed(policy, "upload.txt", "application/javascript"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not match");
    }

    @Test
    void rejectsExecutableEvenWhenPolicyWouldSeeDeclaredJpeg() {
        assertThatThrownBy(() -> FilePolicy.assertImage("upload.txt"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void executableExtensionIsUnsupported() {
        assertThatThrownBy(() -> FilePolicy.resolveContentType("payload.exe"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("unsupported extension");
    }

    @Test
    void defaultPolicyRejectsHtml() {
        assertThatThrownBy(() -> FilePolicy.assertAllowed(policy, "page.html", "text/html"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not allowed");
    }
}
