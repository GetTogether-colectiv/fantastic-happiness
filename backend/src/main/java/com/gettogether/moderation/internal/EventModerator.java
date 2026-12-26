package com.gettogether.moderation.internal;

import com.gettogether.ai.AiProvider;
import com.gettogether.ai.AiProviders;
import com.gettogether.ai.AiUnavailableException;
import com.gettogether.events.SubmittedEvent;
import com.gettogether.shared.PhotoStorage;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaTypeFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.MimeType;

import java.util.Optional;

/** Decides what happens to a submitted event. Anything short of a clear OK is left to an admin. */
@Component
class EventModerator {

    /** Longer descriptions are not sent: they would be costly, and unusual enough to look at. */
    static final int MAX_DESCRIPTION_LENGTH = 5000;
    static final String UNAVAILABLE = "The automatic check was not available";
    static final String TOO_LONG = "The description is too long for the automatic check";
    static final String PICTURE_UNSEEN = "The text looks fine, but no available model could look at the picture";

    private final AiProviders providers;
    private final PhotoStorage photoStorage;

    EventModerator(AiProviders providers, PhotoStorage photoStorage) {
        this.providers = providers;
        this.photoStorage = photoStorage;
    }

    Outcome check(SubmittedEvent event) {
        if (event.description() != null && event.description().length() > MAX_DESCRIPTION_LENGTH) {
            return Outcome.needsAdmin(TOO_LONG);
        }
        ModerationPrompt prompt = ModerationPrompt.of(event);
        Optional<Resource> picture = photoStorage.findByUrl(event.imageUrl());
        try {
            return providers.firstAnswer("check an event", provider -> ask(provider, prompt, picture));
        } catch (AiUnavailableException exception) {
            return Outcome.needsAdmin(UNAVAILABLE);
        }
    }

    private Outcome ask(AiProvider provider, ModerationPrompt prompt, Optional<Resource> picture) {
        ChatClient.ChatClientRequestSpec request = provider.strict().prompt().system(prompt.system());
        if (picture.isPresent() && provider.seesImages()) {
            Resource image = picture.get();
            MimeType type = MediaTypeFactory.getMediaType(image).orElseThrow();
            request.user(user -> user.text(prompt.user()).media(type, image));
        } else {
            request.user(prompt.user());
        }
        Verdict verdict = request.call().entity(Verdict.class, spec -> spec.validateSchema());
        if (verdict.decision() != Verdict.Decision.OK) {
            return Outcome.needsAdmin(verdict.reason());
        }
        if (picture.isPresent() && !provider.seesImages()) {
            return Outcome.needsAdmin(PICTURE_UNSEEN);
        }
        return Outcome.publish();
    }

    /** @param reason why an admin has to look; null when the event can be published */
    record Outcome(boolean approved, String reason) {

        static Outcome publish() {
            return new Outcome(true, null);
        }

        static Outcome needsAdmin(String reason) {
            return new Outcome(false, reason);
        }
    }
}
