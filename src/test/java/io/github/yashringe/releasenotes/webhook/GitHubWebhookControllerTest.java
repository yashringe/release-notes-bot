package io.github.yashringe.releasenotes.webhook;

import io.github.yashringe.releasenotes.release.ReleaseNotesService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "bot.webhook-secret=test-secret")
@AutoConfigureMockMvc
class GitHubWebhookControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private SignatureVerifier verifier;

    @MockitoBean
    private ReleaseNotesService releaseNotesService;

    @Test
    void acceptsSignedReleaseEvent() throws Exception {
        byte[] body = fixture("release-published.json");

        mvc.perform(webhook("release", UUID.randomUUID().toString(), body, verifier.signatureFor(body)))
                .andExpect(status().isAccepted());

        verify(releaseNotesService).handle(argThat(e ->
                e.release().tagName().equals("v1.2.0") && e.repository().fullName().equals("acme/shop")));
    }

    @Test
    void rejectsBadSignature() throws Exception {
        byte[] body = fixture("release-published.json");

        mvc.perform(webhook("release", UUID.randomUUID().toString(), body, "sha256=" + "0".repeat(64)))
                .andExpect(status().isUnauthorized());
        mvc.perform(webhook("release", UUID.randomUUID().toString(), body, null))
                .andExpect(status().isUnauthorized());

        verify(releaseNotesService, never()).handle(any());
    }

    @Test
    void handlesRedeliveryOnlyOnce() throws Exception {
        byte[] body = fixture("release-published.json");
        String deliveryId = UUID.randomUUID().toString();

        mvc.perform(webhook("release", deliveryId, body, verifier.signatureFor(body))).andExpect(status().isAccepted());
        mvc.perform(webhook("release", deliveryId, body, verifier.signatureFor(body)))
                .andExpect(status().isOk())
                .andExpect(content().string("duplicate delivery ignored"));

        verify(releaseNotesService, times(1)).handle(any());
    }

    @Test
    void ignoresDraftsAndOtherActions() throws Exception {
        byte[] created = new String(fixture("release-published.json"), StandardCharsets.UTF_8)
                .replace("\"action\": \"published\"", "\"action\": \"created\"")
                .getBytes(StandardCharsets.UTF_8);

        mvc.perform(webhook("release", UUID.randomUUID().toString(), created, verifier.signatureFor(created)))
                .andExpect(status().isOk());

        verify(releaseNotesService, never()).handle(any());
    }

    @Test
    void answersPing() throws Exception {
        byte[] body = "{\"zen\": \"Keep it logically awesome.\"}".getBytes(StandardCharsets.UTF_8);

        mvc.perform(webhook("ping", UUID.randomUUID().toString(), body, verifier.signatureFor(body)))
                .andExpect(status().isOk())
                .andExpect(content().string("pong"));
    }

    private static MockHttpServletRequestBuilder webhook(String event, String deliveryId, byte[] body, String signature) {
        MockHttpServletRequestBuilder request = post("/webhooks/github")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-GitHub-Event", event)
                .header("X-GitHub-Delivery", deliveryId)
                .content(body);
        if (signature != null) {
            request.header("X-Hub-Signature-256", signature);
        }
        return request;
    }

    private static byte[] fixture(String name) throws IOException {
        return new ClassPathResource("fixtures/" + name).getContentAsByteArray();
    }
}
