package com.mindgrid.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mindgrid.app.data.SkeletonDatabase
import com.mindgrid.app.data.SkeletonEntity
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SkeletonTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun roomWorks() = runTest {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), SkeletonDatabase::class.java)
            .allowMainThreadQueries().build()
        db.dao().insert(SkeletonEntity(name = "a"))
        assertEquals(1, db.dao().count())
        db.close()
    }

    @Test
    fun composeRenders() {
        compose.setContent { SkeletonScreen() }
        compose.onNodeWithText("MINDGRID · 8 tiers").assertIsDisplayed()
    }
}
