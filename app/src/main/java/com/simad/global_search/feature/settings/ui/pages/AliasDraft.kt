package com.simad.global_search.feature.settings.ui.pages

import androidx.compose.runtime.saveable.listSaver
import com.simad.global_search.core.settings.MAX_ALIAS_COUNT
import com.simad.global_search.core.settings.MAX_ALIAS_LENGTH
import com.simad.global_search.core.settings.alphabeticalAliases

internal data class AliasInput(
    val id: Int,
    val text: String = "",
)

internal data class AliasDraft(
    val fields: List<AliasInput>,
    val nextId: Int,
) {
    fun edit(
        id: Int,
        text: String,
        focusedId: Int?,
    ): AliasDraft {
        if (fields.none { it.id == id }) return this
        val updated = fields.map { field ->
            if (field.id == id) field.copy(text = text.take(MAX_ALIAS_LENGTH)) else field
        }
        val blanks = updated.filter { it.text.isBlank() }
        if (blanks.isEmpty() && updated.size < MAX_ALIAS_COUNT) {
            return withNewField(updated)
        }
        val emptyToKeep = blanks.firstOrNull { it.id == focusedId } ?: blanks.firstOrNull()
        return copy(fields = updated.filter { it.text.isNotBlank() || it.id == emptyToKeep?.id })
    }

    val canAddEmpty: Boolean
        get() = fields.size < MAX_ALIAS_COUNT && fields.none { it.text.isBlank() }

    fun removeEmpty(id: Int): AliasDraft = copy(
        fields = fields.filterNot { it.id == id && it.text.isEmpty() },
    )

    fun addEmpty(): AliasDraft = if (canAddEmpty) withNewField(fields) else this

    private fun withNewField(values: List<AliasInput>): AliasDraft = AliasDraft(
        fields = values + AliasInput(id = nextId),
        nextId = nextId + 1,
    )

    companion object {
        fun open(values: List<String>): AliasDraft {
            val saved = values.alphabeticalAliases().take(MAX_ALIAS_COUNT)
            val fields = saved.mapIndexed { index, text -> AliasInput(id = index, text = text) }
            val draft = AliasDraft(fields = fields, nextId = fields.size)
            return if (fields.size < MAX_ALIAS_COUNT) draft.withNewField(fields) else draft
        }

        val Saver = listSaver<AliasDraft, Any>(
            save = { draft ->
                listOf(draft.nextId) + draft.fields.flatMap { listOf(it.id, it.text) }
            },
            restore = { values ->
                AliasDraft(
                    fields = values.drop(1).chunked(2).map { (id, text) ->
                        AliasInput(id = id as Int, text = text as String)
                    },
                    nextId = values.first() as Int,
                )
            },
        )
    }
}
