package com.pantau.cctv.core

import android.util.Log

/**
 * Structured logger abstraction so domain/data components never swallow failures silently.
 */
interface AppLogger {
    fun info(tag: String, message: String)
    fun warn(tag: String, message: String, throwable: Throwable? = null)
    fun error(tag: String, message: String, throwable: Throwable? = null)
}

/**
 * Android Logcat-backed implementation of [AppLogger].
 */
class AndroidAppLogger : AppLogger {
    override fun info(tag: String, message: String) {
        Log.i("PantauID/$tag", message)
    }

    override fun warn(tag: String, message: String, throwable: Throwable?) {
        if (throwable != null) {
            Log.w("PantauID/$tag", message, throwable)
        } else {
            Log.w("PantauID/$tag", message)
        }
    }

    override fun error(tag: String, message: String, throwable: Throwable?) {
        if (throwable != null) {
            Log.e("PantauID/$tag", message, throwable)
        } else {
            Log.e("PantauID/$tag", message)
        }
    }
}
