package com.compsavvy.priorivio.data

import android.content.Context

/** Small settings store. Focus-timer state lives here so it survives process death. */
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("priorivio_prefs", Context.MODE_PRIVATE)

    var theme: String                // SYSTEM | LIGHT | DARK
        get() = sp.getString("theme", "SYSTEM") ?: "SYSTEM"
        set(v) = sp.edit().putString("theme", v).apply()
    var energy: Int                  // 1..3
        get() = sp.getInt("energy", 2)
        set(v) = sp.edit().putInt("energy", v).apply()
    var capacityMinutes: Int
        get() = sp.getInt("capacity", 360)
        set(v) = sp.edit().putInt("capacity", v).apply()
    var focusGoalMinutes: Int
        get() = sp.getInt("focus_goal", 60)
        set(v) = sp.edit().putInt("focus_goal", v).apply()
    var quietHours: Boolean
        get() = sp.getBoolean("quiet", true)
        set(v) = sp.edit().putBoolean("quiet", v).apply()
    var speakConfirmations: Boolean
        get() = sp.getBoolean("speak", false)
        set(v) = sp.edit().putBoolean("speak", v).apply()
    var voiceLang: String
        get() = sp.getString("voice_lang", "en-IN") ?: "en-IN"
        set(v) = sp.edit().putString("voice_lang", v).apply()

    // Focus timer persistence
    var focusEndAt: Long
        get() = sp.getLong("focus_end", 0L)
        set(v) = sp.edit().putLong("focus_end", v).apply()
    var focusStartedAt: Long
        get() = sp.getLong("focus_start", 0L)
        set(v) = sp.edit().putLong("focus_start", v).apply()
    var focusMinutes: Int
        get() = sp.getInt("focus_minutes", 25)
        set(v) = sp.edit().putInt("focus_minutes", v).apply()
    var focusTaskId: String?
        get() = sp.getString("focus_task", null)
        set(v) = sp.edit().putString("focus_task", v).apply()
}
