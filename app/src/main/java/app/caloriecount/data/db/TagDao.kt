package app.caloriecount.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TagDao {
    @Query("SELECT * FROM food_tag ORDER BY position, id")
    fun observeAll(): Flow<List<FoodTag>>

    @Query("SELECT * FROM food_tag ORDER BY position, id")
    suspend fun all(): List<FoodTag>

    @Query("SELECT * FROM food_tag WHERE id = :id")
    suspend fun byId(id: Long): FoodTag?

    @Insert suspend fun insert(tag: FoodTag): Long
    @Insert suspend fun insertAll(tags: List<FoodTag>)
    @Update suspend fun update(tag: FoodTag)
    @Delete suspend fun delete(tag: FoodTag)

    @Query("DELETE FROM food_tag")
    suspend fun deleteAll()
}
