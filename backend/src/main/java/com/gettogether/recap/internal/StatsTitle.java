package com.gettogether.recap.internal;

/**
 * One of the user's two titles, e.g. NIGHT_OWL / "Night Owl" / "7 of your 10 events started at or after 20:00".
 *
 * @param type a stable id the frontend uses to pick the icon
 */
record StatsTitle(String type, String name, String reason) {
}
