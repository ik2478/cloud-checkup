package dev.ikbuilds.cloudcheckup.agent;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
class AskController {

    // Keeps questions (and Bedrock costs) small
    private static final int MAX_QUESTION_LENGTH = 1_000;

    private final ChatClient chatClient;

    AskController(ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    @PostMapping("/ask")
    AskResponse ask(@RequestBody AskRequest request) {
        String question = request.question() == null ? "" : request.question().strip();
        if (question.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ask a question first.");
        }
        if (question.length() > MAX_QUESTION_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Keep questions under " + MAX_QUESTION_LENGTH + " characters.");
        }

        String answer = chatClient.prompt()
                .user(question)
                .call()
                .content();
        return new AskResponse(answer);
    }

    record AskRequest(String question) {
    }

    record AskResponse(String answer) {
    }
}
