package com.ptut.expense.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Schema 34: what was answered to "Same person?" on this phone. [one] sorts before [other], so a pair has one row. */
@Entity(tableName = "person_match", primaryKeys = ["one", "other"])
data class PersonMatchEntity(val one: String, val other: String, val same: Boolean)

/** Schema 34: a person hidden on this phone, back with anything newer than [hiddenAtEpochMillis]. */
@Entity(tableName = "hidden_person")
data class HiddenPersonEntity(@PrimaryKey val id: String, val hiddenAtEpochMillis: Long)
