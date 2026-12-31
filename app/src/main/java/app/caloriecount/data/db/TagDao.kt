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

    @Query("SELECT * FROM food_tag_group ORDER BY position, id")
    fun observeGroups(): Flow<List<FoodTagGroup>>

    @Query("SELECT * FROM food_tag_group ORDER BY position, id")
    suspend fun allGroups(): List<FoodTagGroup>

    @Query("SELECT * FROM food_tag_group WHERE id = :id")
    suspend fun groupById(id: Long): FoodTagGroup?

    @Insert suspend fun insertGroup(group: FoodTagGroup): Long
    @Insert suspend fun insertAllGroups(groups: List<FoodTagGroup>)
    @Update suspend fun updateGroup(group: FoodTagGroup)
    @Delete suspend fun deleteGroup(group: FoodTagGroup)

    @Query("DELETE FROM food_tag_group")
    suspend fun deleteAllGroups()
}
