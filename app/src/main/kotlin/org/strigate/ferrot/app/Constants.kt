package org.strigate.ferrot.app

import org.strigate.ferrot.BuildConfig
import org.strigate.ferrot.domain.model.DownloadSwipeAction

object Constants {
    const val APP_ID = BuildConfig.APPLICATION_ID

    const val NAME = "Ferrot"
    const val NAME_INTERNAL = "ferrot"
    const val LOG_TAG = "_$NAME_INTERNAL"

    object Database {
        const val DATABASE_NAME = "$NAME_INTERNAL.db"
    }

    object Paths {
        const val DOWNLOADS = "downloads"
        const val COOKIES = "cookies"
        const val UPDATES = "updates"
    }

    object Settings {
        const val KEY_WIFI_ONLY_DOWNLOADS_ENABLED =
            "download_wifi_only"
        const val KEY_AUTOMATIC_DUPLICATE_DOWNLOAD_DELETION_ENABLED =
            "auto_duplicate_download_deletion"
        const val KEY_KEEP_SCREEN_AWAKE_ENABLED =
            "keep_screen_awake"
        const val KEY_COOKIES_ENABLED =
            "use_cookies"
        const val KEY_LEFT_SWIPE_ACTION =
            "left_swipe_action"
        const val KEY_RIGHT_SWIPE_ACTION =
            "right_swipe_action"
        const val KEY_AUTOMATIC_APP_UPDATES_ENABLED =
            "auto_updates"
        const val KEY_AUTOMATIC_DEPENDENCY_UPDATES_ENABLED =
            "auto_dependency_updates"
        const val KEY_REMOVE_MEDIA_METADATA_ENABLED =
            "remove_media_metadata"
        const val KEY_INCLUDE_ATTRIBUTION_ENABLED =
            "include_attribution"

        const val DEFAULT_VALUE_WIFI_ONLY_DOWNLOADS_ENABLED = true
        const val DEFAULT_VALUE_AUTOMATIC_DUPLICATE_DOWNLOAD_DELETION_ENABLED = true
        const val DEFAULT_VALUE_KEEP_SCREEN_AWAKE_ENABLED = false
        const val DEFAULT_VALUE_COOKIES_ENABLED = false
        val DEFAULT_VALUE_LEFT_SWIPE_ACTION = DownloadSwipeAction.DELETE
        val DEFAULT_VALUE_RIGHT_SWIPE_ACTION = DownloadSwipeAction.ARCHIVE
        const val DEFAULT_VALUE_AUTOMATIC_APP_UPDATES_ENABLED = true
        const val DEFAULT_VALUE_AUTOMATIC_DEPENDENCY_UPDATES_ENABLED = true
        const val DEFAULT_VALUE_REMOVE_MEDIA_METADATA_ENABLED = false
        const val DEFAULT_VALUE_INCLUDE_ATTRIBUTION_ENABLED = true
    }

    object Notifications {
        object ChannelGroups {
            private const val CHANNEL_GROUP_ID = "$APP_ID.notification.channel.group.id"
            const val CHANNEL_GROUP_ID_FOREGROUND = "$CHANNEL_GROUP_ID.FOREGROUND"
            const val CHANNEL_GROUP_ID_GENERAL = "$CHANNEL_GROUP_ID.GENERAL"

            val ALL_CHANNEL_GROUP_IDS = listOf(
                CHANNEL_GROUP_ID_FOREGROUND,
                CHANNEL_GROUP_ID_GENERAL,
            )
        }

        object Channels {
            private const val CHANNEL_ID = "$APP_ID.notification.channel.id"
            const val CHANNEL_ID_ACTIVE_TASKS = "$CHANNEL_ID.ACTIVE_TASKS"
            const val CHANNEL_ID_UPDATES = "$CHANNEL_ID.UPDATES"
            const val CHANNEL_ID_DOWNLOADED = "$CHANNEL_ID.DOWNLOADED"

            val ALL_CHANNEL_IDS = listOf(
                CHANNEL_ID_ACTIVE_TASKS,
                CHANNEL_ID_UPDATES,
                CHANNEL_ID_DOWNLOADED,
            )
        }

        object Groups {
            private const val GROUP_ID = "$APP_ID.notification.group.id"
            const val GROUP_ID_DOWNLOADED = "${GROUP_ID}.DOWNLOADED"
        }
    }

    object Work {
        const val PENDING_DELETE_DELAY_MILLIS = 5_000L

        object Name {
            private const val NAME = "$APP_ID.work"
            private const val KEY = "$APP_ID.key"
            private const val ONETIME = "$NAME.onetime"
            private const val PERIODIC = "$NAME.periodic"

            const val ONETIME_DOWNLOAD =
                "$ONETIME.DOWNLOAD"
            const val ONETIME_REFRESH_DOWNLOAD_METADATA =
                "$ONETIME.REFRESH_DOWNLOAD_METADATA"
            const val ONETIME_DOWNLOAD_AVAILABLE_UPDATE =
                "$ONETIME.DOWNLOAD_AVAILABLE_UPDATE"
            const val ONETIME_UPDATE_DEPENDENCIES =
                "$ONETIME.UPDATE_DEPENDENCIES"

            const val ONETIME_SAVE_DOWNLOADS =
                "$ONETIME.SAVE_DOWNLOADS"
            const val ONETIME_DELETE_DOWNLOADS =
                "$ONETIME.DELETE_DOWNLOADS"
            const val ONETIME_DELETE_PENDING_DOWNLOADS_DELAYED =
                "$ONETIME.DELETE_PENDING_DOWNLOADS_DELAYED"
            const val ONETIME_DELETE_PENDING_DOWNLOAD_DELAYED =
                "$ONETIME.DELETE_PENDING_DOWNLOAD_DELAYED"
            const val ONETIME_DELETE_PENDING_DOWNLOADS_IMMEDIATE =
                "$ONETIME.DELETE_PENDING_DOWNLOADS_IMMEDIATE"
            const val ONETIME_DELETE_DUPLICATE_DOWNLOADS =
                "$ONETIME.DELETE_DUPLICATE_DOWNLOADS"
            const val ONETIME_DELETE_ORPHAN_DOWNLOAD_FILES =
                "$ONETIME.DELETE_ORPHAN_DOWNLOAD_FILES"

            const val PERIODIC_DOWNLOAD_AVAILABLE_UPDATE =
                "$PERIODIC.DOWNLOAD_AVAILABLE_UPDATE"
            const val PERIODIC_UPDATE_DEPENDENCIES =
                "$PERIODIC.UPDATE_DEPENDENCIES"
            const val PERIODIC_DELETE_DUPLICATE_DOWNLOADS =
                "$PERIODIC.DELETE_DUPLICATE_DOWNLOADS"
            const val PERIODIC_DELETE_ORPHAN_DOWNLOADS =
                "$PERIODIC.DELETE_ORPHAN_DOWNLOAD_FILES"

            const val KEY_ID = "$KEY.ID"
            const val KEY_DOWNLOAD_IDS = "key_download_ids"
            const val KEY_MEDIA_TYPE = "key_media_type"
            const val KEY_DELAY_MILLIS = "key_delay_millis"
            const val KEY_WIFI_ONLY_DOWNLOADS_ENABLED = "$KEY.wifi_only"
        }

        object Tag {
            private const val TAG = "$APP_ID.tag"
            const val DOWNLOAD_AVAILABLE_UPDATE = "$TAG.DOWNLOAD_AVAILABLE_UPDATE"
            const val SAVE_DOWNLOAD_PREFIX = "save_download_"
        }
    }

    object State {
        const val KEY_FIRST_RUN_MILLIS =
            "first_run_millis"
        const val KEY_BOOT_TIME_MILLIS =
            "boot_time_millis"
        const val KEY_DOWNLOADS_GRID_LAYOUT_ENABLED =
            "downloads_grid_layout_enabled"
        const val KEY_ARCHIVED_DOWNLOADS_GRID_LAYOUT_ENABLED =
            "archived_downloads_grid_layout_enabled"
        const val KEY_LAST_AVAILABLE_UPDATE_CHECK_MILLIS =
            "last_available_update_check_millis"
        const val KEY_LAST_DEPENDENCY_UPDATE_CHECK_MILLIS =
            "last_dependency_update_check_millis"

        const val DEFAULT_VALUE_BOOT_TIME_MILLIS = 0L
        const val DEFAULT_VALUE_DOWNLOADS_GRID_LAYOUT_ENABLED = false
        const val DEFAULT_VALUE_ARCHIVED_DOWNLOADS_GRID_LAYOUT_ENABLED = false
        const val DEFAULT_VALUE_LAST_AVAILABLE_UPDATE_CHECK_MILLIS = 0L
        const val DEFAULT_VALUE_LAST_DEPENDENCY_UPDATE_CHECK_MILLIS = 0L
    }

    object Extras {
        private const val EXTRA = "$APP_ID.intent.extra"

        const val EXTRA_ACTION = "$EXTRA.ACTION"
        const val EXTRA_NOTIFICATION_ACTION = "$EXTRA.NOTIFICATION_ACTION"
        const val EXTRA_AVAILABLE_UPDATE_APK_FILE_PATH = "$EXTRA.AVAILABLE_UPDATE_APK_FILE_PATH"
        const val EXTRA_AVAILABLE_UPDATE_VERSION_TAG = "$EXTRA.AVAILABLE_UPDATE_VERSION_TAG"

        const val EXTRA_SHARED_URL_UID = "$EXTRA.SHARED_URL_UID"
        const val EXTRA_SHARED_URL = "$EXTRA.SHARED_URL"

        const val EXTRA_DOWNLOAD_ID = "$EXTRA.DOWNLOAD_ID"
        const val EXTRA_SHARE_FILE_PATH = "$EXTRA.SHARE_FILE_PATH"
    }

    object Action {
        private const val ACTION = "$APP_ID.intent.action"

        const val ACTION_AVAILABLE_UPDATE_NOTIFICATION = "$ACTION.AVAILABLE_UPDATE_NOTIFICATION"
        const val ACTION_INSTALL_AVAILABLE_UPDATE = "$ACTION.INSTALL_AVAILABLE_UPDATE"
        const val ACTION_START_DOWNLOAD_FROM_SHARE = "$ACTION.START_DOWNLOAD_FROM_SHARE"
        const val ACTION_NAVIGATE_DOWNLOADS = "$ACTION.NAVIGATE_DOWNLOADS"
        const val ACTION_NAVIGATE_DOWNLOAD = "$ACTION.NAVIGATE_DOWNLOAD"
        const val ACTION_DOWNLOAD_NOTIFICATION = "$ACTION.DOWNLOAD_NOTIFICATION"
    }
}
