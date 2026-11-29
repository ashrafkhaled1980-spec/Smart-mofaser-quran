package com.example.util

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val HARNESS_META_PREFS = "app_check_harness_meta"
private const val KEY_HARNESS_TOKEN_RECEIVED = "harness_token_received"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

@Volatile
var activeAppCheckProviderLabel: String = "uninitialized"
    private set

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val appContext = context.applicationContext ?: context
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            FirebaseApp.initializeApp(appContext)
        }

        val intentDebugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
        val metaPrefs = appContext.getSharedPreferences(HARNESS_META_PREFS, Context.MODE_PRIVATE)

        if (BuildConfig.DEBUG && !intentDebugToken.isNullOrEmpty()) {
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val prefs = appContext.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            // Synchronous commit() before DebugAppCheckProviderFactory reads it
            prefs.edit()
                .putString(DEBUG_SECRET_KEY, intentDebugToken)
                .commit()
            metaPrefs.edit()
                .putBoolean(KEY_HARNESS_TOKEN_RECEIVED, true)
                .commit()
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            activeAppCheckProviderLabel = "Debug (harness token)"
            Log.d(TAG, "DebugAppCheckProviderFactory installed with harness token.")
            return
        }

        if (BuildConfig.DEBUG && metaPrefs.getBoolean(KEY_HARNESS_TOKEN_RECEIVED, false)) {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            activeAppCheckProviderLabel = "Debug (saved harness token)"
            Log.d(TAG, "DebugAppCheckProviderFactory installed from saved harness token.")
            return
        }

        // Physical device APK launches without a registered debug token must attest via reCAPTCHA Enterprise
        val resId = appContext.resources.getIdentifier(
            RECAPTCHA_SITE_KEY_RES,
            "string",
            appContext.packageName
        )
        val siteKey = when {
            resId != 0 -> appContext.getString(resId)
            else -> runCatching { appContext.getString(R.string.recaptcha_site_key) }.getOrDefault("")
        }

        if (siteKey.isNotBlank()) {
            val appCheck = FirebaseAppCheck.getInstance()
            appCheck.installAppCheckProviderFactory(
                RecaptchaAppCheckProviderFactory.getInstance(siteKey)
            )
            activeAppCheckProviderLabel = "reCAPTCHA Enterprise"
            Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
            // Pre-warm reCAPTCHA Enterprise client early so the first AI Scholar call has a valid token ready
            appCheck.getAppCheckToken(false)
                .addOnFailureListener { e ->
                    Log.w(TAG, "Initial App Check pre-warm failed: ${e.message}", e)
                }
        } else if (BuildConfig.DEBUG) {
            Log.w(TAG, "recaptcha_site_key missing; falling back to DebugAppCheckProviderFactory.")
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            activeAppCheckProviderLabel = "Debug (no site key)"
        } else {
            activeAppCheckProviderLabel = "Missing recaptcha_site_key"
            Log.e(TAG, "recaptcha_site_key string resource missing or blank.")
        }
    } catch (e: Exception) {
        activeAppCheckProviderLabel = "Init error: ${e.message}"
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
