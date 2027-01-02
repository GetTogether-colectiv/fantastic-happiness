package com.gettogether.ai;

/** No model gave a usable answer: none is configured, or all of them failed. */
public class AiUnavailableException extends RuntimeException {

    public AiUnavailableException() {
        super("No AI model could answer");
    }
}
