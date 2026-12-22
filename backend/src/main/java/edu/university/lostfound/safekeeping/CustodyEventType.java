package edu.university.lostfound.safekeeping;

/** Custody event values stored in custody_events.event_type (aligned with the DB CHECK). */
public enum CustodyEventType {
    REPORTED,
    DEPOSITED,
    TRANSFERRED,
    RELEASED,
    COLLECTED
}
