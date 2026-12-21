package com.simad.global_search.platform.access

import android.os.Bundle
import androidx.core.os.bundleOf
import com.simad.global_search.core.search.SearchSource
import java.util.UUID

internal enum class AccessAction {
    Permission,
    AppSettings,
    SharedSettings,
    Folder,
    Management,
    Hide,
    Close,
}

internal sealed interface AccessStage {
    data class Prompt(
        val message: Int? = null,
        val settingsRequired: Boolean = false,
    ) : AccessStage

    data class Accepted(
        val action: AccessAction,
        val waitingForAnimation: Boolean,
        val prompt: Prompt = Prompt(),
    ) : AccessStage

    data class Dispatched(
        val action: AccessAction,
        val rationaleBeforeRequest: Boolean = false,
    ) : AccessStage

    data object SavingFolder : AccessStage
}

internal data class SearchAccessOperation(
    val request: SearchAccessRequest,
    val stage: AccessStage,
    val id: String = UUID.randomUUID().toString(),
) {
    fun save(): Bundle = bundleOf(
        "id" to id,
        "source" to request.source.name,
        "purpose" to request.purpose.name,
        "initialFolder" to request.initialFolder,
        "accepted" to (stage as? AccessStage.Accepted)?.action?.name,
        "step" to (stage as? AccessStage.Dispatched)?.action?.name,
        "rationaleBeforeRequest" to ((stage as? AccessStage.Dispatched)?.rationaleBeforeRequest == true),
        "settingsRequired" to ((stage as? AccessStage.Prompt)?.settingsRequired == true),
        "savingFolder" to (stage == AccessStage.SavingFolder),
        "message" to ((stage as? AccessStage.Prompt)?.message ?: 0),
    )

    companion object {
        fun restore(saved: Bundle?): SearchAccessOperation? {
            saved ?: return null
            val source = SearchSource.entries.firstOrNull { it.name == saved.getString("source") } ?: return null
            val purpose = AccessPurpose.entries.firstOrNull { it.name == saved.getString("purpose") } ?: return null
            val accepted = AccessAction.entries.firstOrNull { it.name == saved.getString("accepted") }
            val dispatched = AccessAction.entries.firstOrNull { it.name == saved.getString("step") }
            val stage = when {
                accepted != null -> AccessStage.Accepted(accepted, waitingForAnimation = false)
                dispatched != null -> AccessStage.Dispatched(dispatched, saved.getBoolean("rationaleBeforeRequest"))
                saved.getBoolean("savingFolder") -> AccessStage.SavingFolder
                else -> AccessStage.Prompt(saved.getInt("message").takeUnless { it == 0 }, saved.getBoolean("settingsRequired"))
            }
            return SearchAccessOperation(
                request = SearchAccessRequest(source, purpose, saved.getString("initialFolder")),
                stage = stage,
                id = saved.getString("id") ?: UUID.randomUUID().toString(),
            )
        }
    }
}
