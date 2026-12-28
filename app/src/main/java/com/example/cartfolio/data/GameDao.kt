package com.example.cartfolio.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
    @Query("SELECT * FROM games")
    fun observeAll(): Flow<List<Game>>

    @Query("SELECT * FROM games")
    suspend fun getAll(): List<Game>

    @Query("SELECT * FROM games WHERE id = :id")
    fun observe(id: Long): Flow<Game?>

    @Query("SELECT COALESCE(MAX(customOrder), -1) + 1 FROM games")
    suspend fun nextOrder(): Int

    @Insert
    suspend fun insert(game: Game): Long

    @Insert
    suspend fun insertAll(games: List<Game>)

    @Update
    suspend fun update(game: Game)

    @Update
    suspend fun updateAll(games: List<Game>)

    @Delete
    suspend fun delete(game: Game)
}
