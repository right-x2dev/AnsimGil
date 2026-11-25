package com.idmlab.ansimgil

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.idmlab.ansimgil.data.AppDatabase
import com.idmlab.ansimgil.data.SaveResult
import com.idmlab.ansimgil.data.ZoneRepository
import com.idmlab.ansimgil.domain.CautionZone
import com.idmlab.ansimgil.domain.DataOrigin
import com.idmlab.ansimgil.domain.DiagramPoint
import com.idmlab.ansimgil.domain.VoiceChoice
import com.idmlab.ansimgil.domain.ZoneLocation
import com.idmlab.ansimgil.domain.ZoneReason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/** T02·T03: 구간 저장·수정·삭제가 DB에 반영되는지 기기에서 확인한다. */
@RunWith(AndroidJUnit4::class)
class ZoneStorageTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: ZoneRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        repo = ZoneRepository(db.zoneDao(), Dispatchers.IO)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun saveEditDelete() = runBlocking {
        val zone = CautionZone(
            id = "z1",
            name = "병원 앞 교차로",
            location = ZoneLocation.Diagram(DiagramPoint(6000.0, 0.0)),
            radiusMeters = 100.0,
            reason = ZoneReason.NARROW_VIEW,
            customReason = null,
            memo = "오른쪽이 잘 안 보임",
            avoidEnabled = true,
            guidanceEnabled = true,
            voiceChoice = VoiceChoice.FAMILY,
            origin = DataOrigin.SELF_REPORTED,
            createdAt = Instant.ofEpochMilli(1000),
            updatedAt = Instant.ofEpochMilli(1000),
        )
        assertEquals(SaveResult.Saved, repo.save(zone))
        val loaded = repo.zones.first().single()
        assertEquals(zone, loaded)

        assertEquals(SaveResult.Saved, repo.save(zone.copy(avoidEnabled = false)))
        assertEquals(false, repo.zones.first().single().avoidEnabled)

        assertTrue(repo.delete("z1"))
        assertTrue(repo.zones.first().isEmpty())
    }
}
