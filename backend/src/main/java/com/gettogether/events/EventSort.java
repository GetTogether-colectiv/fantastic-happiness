package com.gettogether.events;

public enum EventSort {
    FOR_YOU(SortDirection.DESC),
    STARTS_AT(SortDirection.ASC),
    DISTANCE(SortDirection.ASC),
    PUBLISHED(SortDirection.DESC),
    PARTICIPANTS(SortDirection.DESC),
    FILL_RATE(SortDirection.DESC);

    private final SortDirection defaultDirection;

    EventSort(SortDirection defaultDirection) {
        this.defaultDirection = defaultDirection;
    }

    public SortDirection defaultDirection() {
        return defaultDirection;
    }
}
