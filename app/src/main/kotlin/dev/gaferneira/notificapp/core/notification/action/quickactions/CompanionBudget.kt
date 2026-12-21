package dev.gaferneira.notificapp.core.notification.action.quickactions

internal data class ActiveCompanion(val tag: String, val postTime: Long)

internal object CompanionBudget {
    /** Leaves room for Notificapp's other notifications under Android's 50-notification limit. */
    const val MAX_COMPANIONS = 40

    fun tagsToEvict(active: List<ActiveCompanion>, incomingTag: String, max: Int = MAX_COMPANIONS): List<String> {
        require(max > 0)
        if (active.size < max || active.any { it.tag == incomingTag }) return emptyList()

        return active.sortedWith(compareBy(ActiveCompanion::postTime, ActiveCompanion::tag))
            .take(active.size - max + 1)
            .map(ActiveCompanion::tag)
    }
}
