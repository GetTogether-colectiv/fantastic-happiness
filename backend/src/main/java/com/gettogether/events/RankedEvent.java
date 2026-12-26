package com.gettogether.events;

public record RankedEvent(EventSummary event, int score, boolean forYou, int similarUsersGoing) {

    public RankedEvent(EventSummary event, int score, boolean forYou) {
        this(event, score, forYou, 0);
    }
}
