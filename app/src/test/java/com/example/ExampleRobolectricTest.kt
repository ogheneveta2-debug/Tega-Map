package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.TegasDatabase
import com.example.data.repository.MapRepository
import com.example.domain.model.SavedPlace
import com.example.domain.model.SavedPlaceType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Tega's Map", appName)
    }

    @Test
    fun `save place and round trip GeoJSON export import in Room`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, TegasDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = MapRepository(db)

        repo.savePlace(
            SavedPlace(
                name = "Marina Pier",
                address = "Lagos Island",
                notes = "Scenic waterfront",
                folderName = "Travel",
                type = SavedPlaceType.FAVOURITE,
                latitude = 6.45,
                longitude = 3.39
            )
        )

        val places = repo.savedPlacesFlow.first()
        assertEquals(1, places.size)
        assertEquals("Marina Pier", places.first().name)

        val geoJson = repo.exportSavedPlacesToGeoJson(places, emptyList())
        assertTrue(geoJson.contains("FeatureCollection"))
        assertTrue(geoJson.contains("Marina Pier"))

        db.savedPlaceDao().clearAll()
        val imported = repo.importGeoJson(geoJson).getOrThrow()
        assertEquals(1, imported)
        val restored = repo.savedPlacesFlow.first()
        assertEquals("Marina Pier", restored.first().name)
        db.close()
    }
}
