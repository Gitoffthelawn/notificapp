package dev.gaferneira.notificapp.core.notification.action.quickactions

import android.content.Context
import android.content.pm.PackageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class AndroidQuickActionHandlerResolver
@Inject
constructor(
    @ApplicationContext private val context: Context,
) : QuickActionHandlerResolver {
    override fun canHandle(target: QuickActionTarget): Boolean = when (target) {
        is QuickActionTarget.CopyText, QuickActionTarget.OpenDetails -> true
        else -> context.packageManager.resolveActivity(target.toIntent(context), PackageManager.MATCH_DEFAULT_ONLY) != null
    }
}
