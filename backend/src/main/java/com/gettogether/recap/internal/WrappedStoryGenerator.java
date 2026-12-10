package com.gettogether.recap.internal;

interface WrappedStoryGenerator {

    GeneratedStory generate(WrappedPrompt prompt, WrappedValidator validator);

    record GeneratedStory(WrappedStory story, String provider) {
    }
}
