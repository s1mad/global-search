package com.simad.global_search.feature.search.providers.settings

import android.provider.Settings
import com.simad.global_search.R

internal data class SettingEntry(
    val id: String,
    @androidx.annotation.StringRes val title: Int,
    val action: String,
    val aliases: List<String>,
)

internal val systemSettings = listOf(
    SettingEntry(
        id = "wifi",
        title = R.string.system_setting_wifi,
        action = Settings.ACTION_WIFI_SETTINGS,
        aliases = listOf(
            "wifi",
            "вайфай",
            "wi-fi",
            "интернет",
            "internet",
        ),
    ),
    SettingEntry(
        id = "bluetooth",
        title = R.string.system_setting_bluetooth,
        action = Settings.ACTION_BLUETOOTH_SETTINGS,
        aliases = listOf(
            "блютуз",
            "блютус",
        ),
    ),
    SettingEntry(
        id = "battery",
        title = R.string.system_setting_battery,
        action = Settings.ACTION_BATTERY_SAVER_SETTINGS,
        aliases = listOf(
            "battery",
            "батарея",
            "питание",
        ),
    ),
    SettingEntry(
        id = "display",
        title = R.string.system_setting_display,
        action = Settings.ACTION_DISPLAY_SETTINGS,
        aliases = listOf(
            "яркость",
            "brightness",
            "дисплей",
        ),
    ),
    SettingEntry(
        id = "sound",
        title = R.string.system_setting_sound,
        action = Settings.ACTION_SOUND_SETTINGS,
        aliases = listOf(
            "volume",
            "громкость",
            "ringtone",
            "мелодия",
        ),
    ),
    SettingEntry(
        id = "notifications",
        title = R.string.system_setting_notifications,
        action = Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS,
        aliases = listOf("оповещения"),
    ),
    SettingEntry(
        id = "apps",
        title = R.string.system_setting_apps,
        action = Settings.ACTION_APPLICATION_SETTINGS,
        aliases = listOf(
            "apps",
            "programs",
            "программы",
        ),
    ),
    SettingEntry(
        id = "location",
        title = R.string.system_setting_location,
        action = Settings.ACTION_LOCATION_SOURCE_SETTINGS,
        aliases = listOf(
            "gps",
            "местоположение",
        ),
    ),
    SettingEntry(
        id = "security",
        title = R.string.system_setting_security,
        action = Settings.ACTION_SECURITY_SETTINGS,
        aliases = listOf(
            "password",
            "пароль",
        ),
    ),
    SettingEntry(
        id = "privacy",
        title = R.string.system_setting_privacy,
        action = Settings.ACTION_PRIVACY_SETTINGS,
        aliases = listOf("приватность"),
    ),
    SettingEntry(
        id = "storage",
        title = R.string.system_setting_storage,
        action = Settings.ACTION_INTERNAL_STORAGE_SETTINGS,
        aliases = listOf(
            "память",
            "memory",
        ),
    ),
    SettingEntry(
        id = "language",
        title = R.string.system_setting_language,
        action = Settings.ACTION_LOCALE_SETTINGS,
        aliases = listOf(
            "language",
            "язык",
        ),
    ),
    SettingEntry(
        id = "accessibility",
        title = R.string.system_setting_accessibility,
        action = Settings.ACTION_ACCESSIBILITY_SETTINGS,
        aliases = listOf("доступность"),
    ),
    SettingEntry(
        id = "date",
        title = R.string.system_setting_date,
        action = Settings.ACTION_DATE_SETTINGS,
        aliases = listOf(
            "time",
            "время",
            "date",
            "дата",
        ),
    ),
    SettingEntry(
        id = "vpn",
        title = R.string.system_setting_vpn,
        action = Settings.ACTION_VPN_SETTINGS,
        aliases = listOf("впн"),
    ),
    SettingEntry(
        id = "wireless",
        title = R.string.system_setting_wireless,
        action = Settings.ACTION_WIRELESS_SETTINGS,
        aliases = listOf(
            "network",
            "сеть",
            "мобильный интернет",
        ),
    ),
    SettingEntry(
        id = "airplane",
        title = R.string.system_setting_airplane,
        action = Settings.ACTION_AIRPLANE_MODE_SETTINGS,
        aliases = listOf(
            "самолёт",
            "flight",
        ),
    ),
    SettingEntry(
        id = "mobile",
        title = R.string.system_setting_mobile,
        action = Settings.ACTION_NETWORK_OPERATOR_SETTINGS,
        aliases = listOf(
            "оператор",
            "sim",
            "сим",
        ),
    ),
    SettingEntry(
        id = "roaming",
        title = R.string.system_setting_roaming,
        action = Settings.ACTION_DATA_ROAMING_SETTINGS,
        aliases = listOf(
            "roaming",
            "роуминг",
        ),
    ),
    SettingEntry(
        id = "apn",
        title = R.string.system_setting_apn,
        action = Settings.ACTION_APN_SETTINGS,
        aliases = listOf(
            "apn",
            "апн",
        ),
    ),
    SettingEntry(
        id = "data",
        title = R.string.system_setting_data,
        action = Settings.ACTION_DATA_USAGE_SETTINGS,
        aliases = listOf(
            "трафик",
            "traffic",
        ),
    ),
    SettingEntry(
        id = "nfc",
        title = R.string.system_setting_nfc,
        action = Settings.ACTION_NFC_SETTINGS,
        aliases = listOf(
            "нфс",
            "бесконтактный",
        ),
    ),
    SettingEntry(
        id = "payments",
        title = R.string.system_setting_payments,
        action = Settings.ACTION_NFC_PAYMENT_SETTINGS,
        aliases = listOf(
            "кошелёк",
            "wallet",
            "payments",
        ),
    ),
    SettingEntry(
        id = "cast",
        title = R.string.system_setting_cast,
        action = Settings.ACTION_CAST_SETTINGS,
        aliases = listOf(
            "cast",
            "трансляция",
            "chromecast",
        ),
    ),
    SettingEntry(
        id = "print",
        title = R.string.system_setting_print,
        action = Settings.ACTION_PRINT_SETTINGS,
        aliases = listOf(
            "printer",
            "принтер",
        ),
    ),
    SettingEntry(
        id = "sync",
        title = R.string.system_setting_sync,
        action = Settings.ACTION_SYNC_SETTINGS,
        aliases = listOf(
            "аккаунт",
            "account",
            "синхронизация",
        ),
    ),
    SettingEntry(
        id = "defaults",
        title = R.string.system_setting_defaults,
        action = Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS,
        aliases = listOf(
            "default apps",
            "по умолчанию",
        ),
    ),
    SettingEntry(
        id = "keyboard",
        title = R.string.system_setting_keyboard,
        action = Settings.ACTION_INPUT_METHOD_SETTINGS,
        aliases = listOf(
            "keyboard",
            "клавиатура",
            "ввод",
        ),
    ),
    SettingEntry(
        id = "hardware_keyboard",
        title = R.string.system_setting_hardware_keyboard,
        action = Settings.ACTION_HARD_KEYBOARD_SETTINGS,
        aliases = listOf(
            "physical keyboard",
            "внешняя клавиатура",
        ),
    ),
    SettingEntry(
        id = "dictionary",
        title = R.string.system_setting_dictionary,
        action = Settings.ACTION_USER_DICTIONARY_SETTINGS,
        aliases = listOf(
            "dictionary",
            "словарь",
        ),
    ),
    SettingEntry(
        id = "voice",
        title = R.string.system_setting_voice,
        action = Settings.ACTION_VOICE_INPUT_SETTINGS,
        aliases = listOf(
            "voice",
            "голос",
        ),
    ),
    SettingEntry(
        id = "night",
        title = R.string.system_setting_night,
        action = Settings.ACTION_NIGHT_DISPLAY_SETTINGS,
        aliases = listOf(
            "night light",
            "ночной свет",
            "защита зрения",
        ),
    ),
    SettingEntry(
        id = "screensaver",
        title = R.string.system_setting_screensaver,
        action = Settings.ACTION_DREAM_SETTINGS,
        aliases = listOf(
            "screensaver",
            "заставка",
        ),
    ),
    SettingEntry(
        id = "captions",
        title = R.string.system_setting_captions,
        action = Settings.ACTION_CAPTIONING_SETTINGS,
        aliases = listOf(
            "captions",
            "субтитры",
        ),
    ),
    SettingEntry(
        id = "developer",
        title = R.string.system_setting_developer,
        action = Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS,
        aliases = listOf(
            "developer",
            "разработчик",
            "отладка",
            "usb debugging",
        ),
    ),
    SettingEntry(
        id = "about",
        title = R.string.system_setting_about,
        action = Settings.ACTION_DEVICE_INFO_SETTINGS,
        aliases = listOf(
            "about",
            "версия",
            "модель",
        ),
    ),
    SettingEntry(
        id = "notification_access",
        title = R.string.system_setting_notification_access,
        action = Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS,
        aliases = listOf(
            "notification access",
            "чтение уведомлений",
        ),
    ),
    SettingEntry(
        id = "battery_optimization",
        title = R.string.system_setting_battery_optimization,
        action = Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS,
        aliases = listOf(
            "optimization",
            "оптимизация",
            "фоновая работа",
        ),
    ),
    SettingEntry(
        id = "webview",
        title = R.string.system_setting_webview,
        action = Settings.ACTION_WEBVIEW_SETTINGS,
        aliases = listOf(
            "webview",
            "вебвью",
        ),
    ),
    SettingEntry(
        id = "home",
        title = R.string.system_setting_home,
        action = Settings.ACTION_HOME_SETTINGS,
        aliases = listOf(
            "launcher",
            "лаунчер",
            "рабочий стол",
        ),
    ),
    SettingEntry(
        id = "all",
        title = R.string.system_setting_all,
        action = Settings.ACTION_SETTINGS,
        aliases = listOf(
            "settings",
            "настройки",
        ),
    ),
)
