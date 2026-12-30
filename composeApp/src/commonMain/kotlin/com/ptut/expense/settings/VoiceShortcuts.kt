package com.ptut.expense.settings

/** The two ways to the talking panel from outside the app. The phone asks the person before it places either. */
interface VoiceShortcuts {
    val offersWidget: Boolean
    val offersTile: Boolean

    fun addWidget()

    /** [onAlreadyThere] because the phone then shows nothing at all. */
    fun addTile(onAlreadyThere: () -> Unit)
}

/** iPhone has neither. */
object NoVoiceShortcuts : VoiceShortcuts {
    override val offersWidget = false
    override val offersTile = false

    override fun addWidget() = Unit

    override fun addTile(onAlreadyThere: () -> Unit) = Unit
}
