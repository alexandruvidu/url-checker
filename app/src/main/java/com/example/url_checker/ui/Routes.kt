package com.example.url_checker.ui

import kotlinx.serialization.Serializable

// Type-safe navigation routes. The compiler checks every route and its arguments,
// instead of building strings like "result/$id" by hand.

@Serializable object ConsentRoute

@Serializable object HomeRoute

/** The result of one check. The id is saved with the back stack, so it survives process death. */
@Serializable data class ResultRoute(val id: Long)

@Serializable object StatsRoute

@Serializable object SettingsRoute
