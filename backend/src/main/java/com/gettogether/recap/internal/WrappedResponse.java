package com.gettogether.recap.internal;

import com.gettogether.shared.EventCategory;

import java.util.List;

record WrappedResponse(
        int year,
        int eventsAttended,
        long hoursSpent,
        EventCategory favoriteCategory,
        String provider,
        String headline,
        String personality,
        List<Page> pages) {

    record Page(WrappedStory.PageKind kind, String title, String body, List<EventRef> events) {
    }

    record EventRef(Long id, String title, String imageUrl) {
    }
}
