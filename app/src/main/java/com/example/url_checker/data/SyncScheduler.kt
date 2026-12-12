package com.example.url_checker.data

/** Schedules the background work that talks to the cloud. */
interface SyncScheduler {
    /** One-off: sends the queued checks as soon as the phone is online. Safe to call many times. */
    fun scheduleCloudSync()

    /** Periodic: re-checks old SAFE verdicts, since a link can land on a threat list later. */
    fun schedulePeriodicRecheck()
}
