package com.ptut.expense.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.ptut.expense.data.local.entity.QueuedSlipEntity
import com.ptut.expense.data.local.entity.SlipPaymentEntity
import kotlinx.coroutines.flow.Flow

/** The links and the queue row they take. Its writes join the payment's own transaction. */
@Dao
interface SlipPaymentDao {

    @Query("SELECT * FROM slip_payment ORDER BY createdAtEpochMillis")
    fun observeAll(): Flow<List<SlipPaymentEntity>>

    /** Aborts on a clash: one payment has one slip. */
    @Insert
    suspend fun link(row: SlipPaymentEntity)

    @Query("SELECT * FROM slip_payment WHERE paymentId = :paymentId")
    suspend fun linkOf(paymentId: String): SlipPaymentEntity?

    @Query("DELETE FROM slip_payment WHERE paymentId = :paymentId")
    suspend fun unlink(paymentId: String)

    @Query("SELECT * FROM queued_slip WHERE id = :id")
    suspend fun queuedSlip(id: String): QueuedSlipEntity?

    @Query("DELETE FROM queued_slip WHERE id = :id")
    suspend fun removeFromQueue(id: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun putBackInQueue(row: QueuedSlipEntity)
}
