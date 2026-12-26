package com.gettogether.ai;

import org.springframework.ai.chat.client.ChatClient;

/**
 * @param creative   for writing text
 * @param strict     for judging text, with as little randomness as the model allows
 * @param seesImages whether the model can be shown a picture
 */
public record AiProvider(String name, ChatClient creative, ChatClient strict, boolean seesImages) {
}
