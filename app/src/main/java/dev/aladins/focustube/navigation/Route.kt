package dev.aladins.focustube.navigation

import dev.aladins.focustube.domain.model.ApiKey
import kotlinx.serialization.Serializable

/**
 * Every navigation destination in the app, as type-safe routes.
 *
 * Named `Route.X` so they never clash with the `XRoute` composables inside each feature.
 */
sealed interface Route {
    /** Tab: AI picks for the current persona. */
    @Serializable
    data object Picks : Route

    /** Tab: My channels. */
    @Serializable
    data object Channels : Route

    /** Tab: AI and Classic search. */
    @Serializable
    data object Search : Route

    /** Tab: Watch later and History. */
    @Serializable
    data object Library : Route

    /**
     * Full-screen Settings, opened from the gear in the top bar. [openKey]: that key's sheet opens
     * straight away (Add key on the missing-key screen, Paste your key in a guide).
     */
    @Serializable
    data class Settings(val openKey: ApiKey? = null) : Route

    /** 22: first open only, before 01: the two keys explained, with a paste field for each. */
    @Serializable
    data object KeysWelcome : Route

    /** 23: how to get [key], step by step. */
    @Serializable
    data class KeyGuide(val key: ApiKey) : Route

    /** 01: first launch, create the first persona. */
    @Serializable
    data object Welcome : Route

    /** 02: list of active personas, opened from the persona name in the top bar. */
    @Serializable
    data object Personas : Route

    /** 03 in create mode. */
    @Serializable
    data object CreatePersona : Route

    /** 03 in edit mode. */
    @Serializable
    data class EditPersona(val personaId: Long) : Route {
        companion object {
            /** SavedStateHandle key of [personaId] (the property name). */
            const val PERSONA_ID_KEY = "personaId"
        }
    }

    /** 14 / 15: the player for one video (a Short gets the tall layout). */
    @Serializable
    data class Player(val videoId: String) : Route {
        companion object {
            /** SavedStateHandle key of [videoId] (the property name). */
            const val VIDEO_ID_KEY = "videoId"
        }
    }

    /** 09: find a channel and choose which personas follow it. */
    @Serializable
    data object AddChannel : Route

    /** 10: a channel's page. */
    @Serializable
    data class Channel(val channelId: String) : Route {
        companion object {
            /** SavedStateHandle key of [channelId] (the property name). */
            const val CHANNEL_ID_KEY = "channelId"
        }
    }

    /**
     * 21: a saved roadmap. The tabs stay visible (Picks); Back returns to the list. [sameTopic]: it
     * was opened because its topic was built again with other regions (a note says so).
     */
    @Serializable
    data class Roadmap(val roadmapId: Long, val sameTopic: Boolean = false) : Route {
        companion object {
            /** SavedStateHandle keys of [roadmapId] and [sameTopic]. */
            const val ROADMAP_ID_KEY = "roadmapId"
            const val SAME_TOPIC_KEY = "sameTopic"
        }
    }

    /** 04: archived personas with Restore. */
    @Serializable
    data object ArchivedPersonas : Route
}
