package com.example.url_checker.di

import javax.inject.Qualifier

/**
 * The repository gets two [com.example.url_checker.data.UrlClassifier]s, so Hilt needs a name for each.
 * A typo in an annotation is a compile error, which a string in @Named would not be.
 */

/** The model that runs on the phone. Nothing leaves the device. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class LocalClassifier

/** Safe Browsing and URLhaus. Only gets the stripped link. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class CloudClassifier
