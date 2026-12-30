package com.ptut.expense.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.ptut.expense.domain.shared.SlipPayment

/** Schema 35: the group payment a slip on this phone made ([made]) or was matched to. Never synced and not in a backup. */
@Entity(tableName = "slip_payment")
data class SlipPaymentEntity(
    @PrimaryKey val paymentId: String,
    /** The member the slip names, who for money in is the one who paid. */
    val toMemberId: String,
    val payee: String,
    val slipId: String,
    val slipHash: String,
    val reference: String?,
    val made: Boolean,
    val createdAtEpochMillis: Long,
)

fun SlipPaymentEntity.toDomain() = SlipPayment(paymentId, memberId = toMemberId, payee, slipId, slipHash, reference, made)
