package com.simad.global_search.platform

import android.content.Context
import android.content.Intent

internal fun Context.startExternalActivity(intent: Intent) {
    startActivity(intent.inExternalTask())
}

internal fun externalActivityChooser(intents: List<Intent>): Intent {
    val targets = intents.map { it.inExternalTask() }
    return Intent.createChooser(targets.first(), null).putExtra(Intent.EXTRA_INITIAL_INTENTS, targets.drop(1).toTypedArray())
}

private fun Intent.inExternalTask(): Intent = Intent(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
