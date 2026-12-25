package com.tambapps.pokemon.alakastats

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.DATA_DIR_PROPERTY
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.createTeamSetsKStore
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class DesktopAppTest {

    private lateinit var dataDir: File

    @BeforeTest
    fun useTemporaryData() {
        dataDir = createTempDirectory("alakastats").toFile()
        System.setProperty(DATA_DIR_PROPERTY, dataDir.path)
    }

    @AfterTest
    fun deleteTemporaryData() {
        System.clearProperty(DATA_DIR_PROPERTY)
        dataDir.deleteRecursively()
    }

    // the real modules: a missing dependency, or one that only fails on the JVM, fails here rather than at launch
    @Test
    fun startsWithoutTheScreensNeedingAWebView() = runComposeUiTest {
        setContent { DesktopApp() }
        waitUntil(timeoutMillis = 20_000) {
            onAllNodesWithContentDescription("Menu").fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithContentDescription("Menu").performClick()
        onNodeWithText("Damage Calc").assertIsDisplayed()
        onAllNodesWithText("Play").assertCountEquals(0)
    }

    @Test
    fun storesItsDataInFiles() = runTest {
        createTeamSetsKStore().set(emptyList())
        assertTrue(File(dataDir, "repositories/team-sets/sets.kstore").exists())
        assertEquals(emptyList(), createTeamSetsKStore().get())
    }
}
