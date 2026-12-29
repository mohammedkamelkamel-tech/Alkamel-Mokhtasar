package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.local.entity.SavedSite
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedSiteDao {

    @Query("SELECT * FROM saved_sites ORDER BY createdAt DESC")
    fun getAllSites(): Flow<List<SavedSite>>

    @Query("SELECT * FROM saved_sites ORDER BY createdAt DESC")
    suspend fun getAllSitesSnapshot(): List<SavedSite>

    @Query("SELECT * FROM saved_sites WHERE id = :id LIMIT 1")
    suspend fun getSiteById(id: Long): SavedSite?

    @Query("SELECT * FROM saved_sites WHERE id = :id LIMIT 1")
    fun observeSiteById(id: Long): Flow<SavedSite?>

    @Query(
        """
        SELECT * FROM saved_sites
        WHERE name LIKE '%' || :escapedQuery || '%' ESCAPE '\'
           OR url LIKE '%' || :escapedQuery || '%' ESCAPE '\'
           OR category LIKE '%' || :escapedQuery || '%' ESCAPE '\'
           OR notes LIKE '%' || :escapedQuery || '%' ESCAPE '\'
        ORDER BY createdAt DESC
        """
    )
    fun searchSites(escapedQuery: String): Flow<List<SavedSite>>

    @Query("SELECT * FROM saved_sites WHERE category = :category ORDER BY createdAt DESC")
    fun getSitesByCategory(category: String): Flow<List<SavedSite>>

    @Query("SELECT DISTINCT category FROM saved_sites WHERE category != '' ORDER BY category ASC")
    fun getAllCategories(): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM saved_sites")
    fun getSiteCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSite(site: SavedSite): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSites(sites: List<SavedSite>): List<Long>

    @Update
    suspend fun updateSite(site: SavedSite): Int

    @Delete
    suspend fun deleteSite(site: SavedSite): Int

    @Query("DELETE FROM saved_sites WHERE id = :id")
    suspend fun deleteSiteById(id: Long): Int

    @Query("DELETE FROM saved_sites")
    suspend fun deleteAllSites(): Int

    @Transaction
    suspend fun replaceAllSites(sites: List<SavedSite>) {
        deleteAllSites()
        if (sites.isNotEmpty()) {
            insertSites(sites)
        }
    }
}
