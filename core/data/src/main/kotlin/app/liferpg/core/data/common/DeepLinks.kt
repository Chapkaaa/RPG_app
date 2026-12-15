package app.liferpg.core.data.common

/**
 * Where a notification or widget tap should land. Sent as an Intent extra to MainActivity
 * (`EXTRA` = one of the values; `habit:<id>` opens one habit).
 */
object DeepLinks {
    const val EXTRA = "app.liferpg.route"
    const val HERO = "hero"
    const val HABITS = "habits"
    const val NOTES_DAILY = "notes_daily"
    const val SETTINGS_NOTIFICATIONS = "settings_notifications"
    fun habit(id: String) = "habit:$id"
    const val MAIN_ACTIVITY = "app.liferpg.MainActivity"
}
