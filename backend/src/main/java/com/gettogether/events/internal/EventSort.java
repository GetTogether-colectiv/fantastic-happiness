package com.gettogether.events.internal;

import com.gettogether.shared.BadRequestException;

import java.util.Arrays;

enum EventSort {

    FOR_YOU("forYou"),
    SOONEST("soonest");

    private final String parameter;

    EventSort(String parameter) {
        this.parameter = parameter;
    }

    static EventSort fromParameter(String value) {
        return Arrays.stream(values())
                .filter(sort -> sort.parameter.equalsIgnoreCase(value.trim()))
                .findFirst()
                .orElseThrow(() -> new BadRequestException("sort must be forYou or soonest"));
    }
}