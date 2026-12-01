package com.example.guardian_plus_mobile_app.features.auth.domain

/**
 * The account a still valid session token names no longer exists on the platform (e.g. its data was reset), so the
 * session can never be used again.
 */
class UserAccountNotFoundException(message: String) : Exception(message)
