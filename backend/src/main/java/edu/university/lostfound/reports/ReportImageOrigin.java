package edu.university.lostfound.reports;

/**
 * Where a report's displayed or stored image came from.
 *
 * <p>Only {@link #USER_UPLOAD} images are real photos supplied by a reporter.
 * {@link #DEFAULT} is a system category placeholder and must never be treated
 * as evidence about the item. {@link #NONE} means no display image exists.
 */
public enum ReportImageOrigin {
    USER_UPLOAD,
    DEFAULT,
    NONE
}
