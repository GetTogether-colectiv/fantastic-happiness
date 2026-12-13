package com.gettogether.participation.internal;

import com.gettogether.participation.ParticipationStatus;

interface StatusCount {
    ParticipationStatus getStatus();
    Long getTotal();
}
