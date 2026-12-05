package com.priceraahi.app

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.priceraahi.app.core.AlertType
import com.priceraahi.app.core.Availability
import com.priceraahi.app.core.ScreenReading
import com.priceraahi.app.core.Store
import com.priceraahi.app.data.Outcome
import com.priceraahi.app.data.Settings
import com.priceraahi.app.data.TrackingRepository
import com.priceraahi.app.data.db.AppDatabase
import com.priceraahi.app.notify.Notifier
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrackingRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: TrackingRepository

    @Before fun setUp() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        val settings = Settings(ctx).apply { setServerUrl("") }
        repo = TrackingRepository(db.dao(), settings, Notifier(ctx))
    }

    @After fun tearDown() = db.close()

    @Test fun trackLinkWithoutServerHasNoInventedPrice() = runBlocking {
        val r = repo.trackLink("Look https://www.amazon.in/Some-Phone/dp/B0CS5XW6TN/ref=x")
        assertTrue(r is Outcome.Ok)
        val t = repo.observeTracked().first().single()
        assertEquals(Store.AMAZON, t.store)
        assertEquals("B0CS5XW6TN", t.product.externalId)
        assertNull("no price may exist before a verified observation", t.latestPrice)
        assertTrue(repo.unavailableReason(t).contains("server", ignoreCase = true))
    }

    @Test fun unsupportedLinkIsRejected() = runBlocking {
        assertTrue(repo.trackLink("https://example.com/item") is Outcome.Failed)
    }

    @Test fun screenReadingsBuildHistoryAndAlerts() = runBlocking {
        val reading = ScreenReading("Roadster Men Cotton Pure T-shirt Black", 799.0, 1299.0, 38, Availability.IN_STOCK)
        val id = (repo.saveScreenReading(Store.MYNTRA, reading, null) as Outcome.Ok).value
        repo.setTarget(id, 650.0)
        repo.addManualPrice(id, 649.0, 1299.0)
        val t = repo.observeTracked().first().single()
        assertEquals(2, t.records.size)
        assertEquals(649.0, t.latestPrice!!, 0.0)
        assertEquals(649.0, t.stats!!.lowest, 0.0)
        val types = db.dao().observeAlerts().first().map { it.type }.toSet()
        assertTrue(AlertType.TARGET_REACHED.id in types)
        assertTrue(AlertType.PRICE_DROPPED.id in types)
        assertTrue(AlertType.NEW_LOWEST.id in types)
        // Same observation again inside 12 h: no duplicate alerts.
        val before = db.dao().observeAlerts().first().size
        repo.addManualPrice(id, 649.0, 1299.0)
        assertEquals(before, db.dao().observeAlerts().first().size)
    }
}
