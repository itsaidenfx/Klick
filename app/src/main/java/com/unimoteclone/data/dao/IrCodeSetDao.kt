package com.unimoteclone.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.unimoteclone.data.entity.IrCodeSetEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface IrCodeSetDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(codeSet: IrCodeSetEntity): Long

    @Update
    suspend fun update(codeSet: IrCodeSetEntity): Int

    @Query("SELECT * FROM ir_code_set WHERE brand = :brand")
    fun getByBrand(brand: String): Flow<IrCodeSetEntity?>

    @Query("SELECT * FROM ir_code_set ORDER BY brand ASC")
    fun getAll(): Flow<List<IrCodeSetEntity>>

    @Query("SELECT brand FROM ir_code_set ORDER BY brand ASC")
    fun getAllBrands(): Flow<List<String>>

    @Query("DELETE FROM ir_code_set WHERE brand = :brand")
    suspend fun deleteByBrand(brand: String): Int
}