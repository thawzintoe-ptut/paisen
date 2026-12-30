package com.ptut.expense.platform.photos

import com.ptut.expense.domain.folders.FakeFolders
import com.ptut.expense.domain.folders.WatchedFolder
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class ScanFloorsTest {

    private val folders = FakeFolders(listOf(folder("camera")))
    private var now = 1_000L
    private val marks = FakePictureMarks()
    private val floors = newFloors()

    /** As after a restart: only what was written down is still known. */
    private fun newFloors() = ScanFloors(
        folders,
        marks,
        clock = object : Clock {
            override fun now() = Instant.fromEpochSeconds(now)
        },
    )

    @Test
    fun `a listed folder keeps its floor until the run settles it`() = runTest {
        listCamera()

        assertEquals(0L, folders.scannedThroughSeconds("camera"))

        floors.settle()
        assertEquals(30L, folders.scannedThroughSeconds("camera"))
    }

    @Test
    fun `a failed read is tried again and does not hold its folder`() = runTest {
        listCamera()

        floors.tryAgain("b")
        floors.settle()

        assertEquals(30L, folders.scannedThroughSeconds("camera"))
        assertEquals(setOf("b"), floors.toRetry("camera"))
        assertEquals(emptySet(), floors.toRetry("another folder"))
        assertEquals(setOf("b"), newFloors().toRetry("camera"), "after a restart")
    }

    @Test
    fun `a failed read of a picture this run never handed out changes nothing`() = runTest {
        listCamera()

        floors.tryAgain("unknown")
        floors.settle()

        assertEquals(emptySet(), floors.toRetry("camera"))
    }

    /** One picture still in iCloud, or damaged, and hundreds of newer ones in its folder. */
    @Test
    fun `a picture that never reads stops none of the newer ones`() = runTest {
        val library = List(500) { "p$it" to (100L + it) }
        val read = mutableListOf<String>()

        repeat(4) { read += scan(library, unreadable = setOf("p0", "p7")) }

        assertEquals(498, read.size)
        assertEquals(498, read.toSet().size, "each is read once")
        assertEquals(setOf("p0", "p7"), floors.toRetry("camera"))
    }

    @Test
    fun `a picture that reads later is read once and forgotten`() = runTest {
        val library = List(3) { "p$it" to (100L + it) }
        scan(library, unreadable = setOf("p1"))

        assertEquals(listOf("p1"), scan(library))
        assertEquals(emptySet(), floors.toRetry("camera"))
        assertEquals(emptyList(), scan(library))
    }

    /** An album kept in iCloud fails by the hundred, and its slips come in as Photos brings each one back. */
    @Test
    fun `every failure is tried again in turn`() = runTest {
        val library = List(400) { "p$it" to (100L + it) }
        val all = library.mapTo(mutableSetOf()) { it.first }
        repeat(2) { scan(library, unreadable = all) }

        val back = buildList { repeat(5) { addAll(scan(library, unreadable = all - "p0")) } }

        assertEquals(listOf("p0"), back)
    }

    @Test
    fun `one run tries no more than a hundred again`() = runTest {
        val library = List(150) { "p$it" to (100L + it) }
        scan(library, unreadable = library.mapTo(mutableSetOf()) { it.first })

        assertEquals(100, scan(library).size)
        assertEquals(50, scan(library).size)
        assertEquals(emptyList(), scan(library))
    }

    @Test
    fun `failures of one folder push out none of another`() = runTest {
        scan(listOf("slip" to 100L), unreadable = setOf("slip"))
        folders.watch("screenshots", "screenshots", "screenshots")
        folders.stopWatching("camera")
        val screenshots = List(2_500) { "s$it" to (200L + it / 4) }
        repeat(20) { scan(screenshots, unreadable = screenshots.mapTo(mutableSetOf()) { it.first }) }
        folders.stopWatching("screenshots")
        folders.watch("camera", "camera", "camera")

        assertEquals(listOf("slip"), scan(listOf("slip" to 100L)))
    }

    /** On an iPhone one picture is in Recents and in its app's album. */
    @Test
    fun `a failure of a folder no longer watched is read from the next one that holds it`() = runTest {
        val library = listOf("slip" to 100L)
        scan(library, unreadable = setOf("slip"))
        folders.stopWatching("camera")
        folders.watch("album", "album", "album")

        assertEquals(emptyList(), scan(library, unreadable = setOf("slip")), "still in iCloud")
        assertEquals(listOf("slip"), scan(library))
        assertEquals(emptyList(), scan(library))
    }

    /** It failed under "Allow all", so its folder is past it. Then "Select photos", with that picture ticked. */
    @Test
    fun `a failure is tried again while no floor may move`() = runTest {
        val library = listOf("slip" to 100L, "newer" to 200L)
        scan(library, unreadable = setOf("slip"))

        assertEquals(emptyList(), scan(library, unreadable = setOf("slip"), settles = false))
        assertEquals(listOf("slip"), scan(library, settles = false))
    }

    /** Ticked pictures only: the rest of the list is there and Photos does not say so. */
    @Test
    fun `failures the library hides do not keep the others waiting`() = runTest {
        val library = List(150) { "p$it" to (100L + it) }
        scan(library, unreadable = library.mapTo(mutableSetOf()) { it.first })
        val ticked = library.take(1)

        assertEquals(listOf("p0"), scan(ticked) + scan(ticked))
    }

    @Test
    fun `a failure is handed out as one`() = runTest {
        scan(listOf("slip" to 100L), unreadable = setOf("slip"))

        val listed = floors.list(
            fresh = { _, _, _, _ -> listOf(ListedPicture("new", 200)) },
            again = { ids -> ids.map { ListedPicture(it, 100) } },
        )

        assertEquals(listOf("slip" to true, "new" to false), listed.map { it.id to it.again })
    }

    /** A flat battery can send the clock back years. Lower floors would bring in every old picture again. */
    @Test
    fun `a clock that was reset moves no floor back`() = runTest {
        val library = listOf("old" to 1_800_000_000L, "slip" to 1_800_000_100L)
        now = 1_800_000_200
        scan(library)

        now = 1_000
        assertEquals(emptyList(), scan(library))
        assertEquals(listOf("new"), scan(library + ("new" to 1_800_000_300L)))
        assertEquals(1_800_000_100L, folders.scannedThroughSeconds("camera"))

        now = 1_800_000_400
        assertTrue("old" !in scan(library + ("new" to 1_800_000_300L)))
    }

    /** A run stopped halfway lists its batch again, so nothing it did may be written down. */
    @Test
    fun `a run that never settled writes down no failure`() = runTest {
        listCamera()
        floors.tryAgain("b")

        floors.startListing()
        floors.settle()

        assertEquals(emptySet(), floors.toRetry("camera"))
    }

    /** One run as the importer does it. Every folder holds the whole [library]. Returns what it read. */
    private suspend fun scan(library: List<Pair<String, Long>>, unreadable: Set<String> = emptySet(), settles: Boolean = true): List<String> {
        val pictures = library.map { (id, seconds) -> ListedPicture(id, seconds) }
        val (failed, read) = floors.list(
            settles,
            fresh = { _, after, limit, skip -> pictures.asSequence().filter { it.seconds > after && it.id !in skip }.takeWholeSeconds(limit) { it.seconds } },
            again = { ids -> pictures.filter { it.id in ids } },
        ).map { it.id }.partition { it in unreadable }
        failed.forEach(floors::tryAgain)
        floors.settle()
        now++
        return read
    }

    @Test
    fun `a settled floor is written once`() = runTest {
        listCamera()
        floors.settle()
        folders.recordScan("camera", throughSeconds = 5, checkedAtEpochMillis = 0)

        floors.settle()

        assertEquals(5L, folders.scannedThroughSeconds("camera"))
    }

    @Test
    fun `a run that never settled leaves the floor where it was`() = runTest {
        listCamera()

        floors.startListing()
        floors.settle()

        assertEquals(0L, folders.scannedThroughSeconds("camera"))
    }

    /** A phone that was just filled from the old one dates hundreds of pictures to the same second. */
    @Test
    fun `every picture is read once when far more than a share came in one second`() = runTest {
        val library = List(150) { 10L } + List(450) { 20L } + List(5) { 21L }

        val runs = buildList {
            do {
                val floor = folders.scannedThroughSeconds("camera")
                val listed = library.asSequence().filter { it > floor }.takeWholeSeconds(share = 200) { it }
                if (listed.isNotEmpty()) floors.listedThrough("camera", newest = listed.last())
                floors.settle()
                add(listed.size)
            } while (listed.isNotEmpty())
        }

        assertEquals(listOf(600, 5, 0), runs)
    }

    @Test
    fun `a share that ends with its second takes no more and looks no further`() {
        var looked = 0
        val pictures = listOf(10L, 11L, 12L, 13L, 14L).asSequence().onEach { looked++ }

        assertEquals(listOf(10L, 11L), pictures.takeWholeSeconds(share = 2) { it })
        assertEquals(3, looked)
    }

    @Test
    fun `fewer pictures than a share are all taken`() {
        assertEquals(listOf(10L, 10L, 11L), sequenceOf(10L, 10L, 11L).takeWholeSeconds(share = 200) { it })
        assertEquals(emptyList(), emptySequence<Long>().takeWholeSeconds(share = 200) { it })
    }

    /** More pictures may still land in the second the scan looked in, so that second is listed once more. */
    @Test
    fun `a second that is not over yet is listed again`() = runTest {
        now = 31
        floors.listedThrough("this second", newest = 31)
        floors.listedThrough("the last one", newest = 30)
        floors.listedThrough("long over", newest = 29)
        floors.settle()

        assertEquals(29L, folders.scannedThroughSeconds("this second"))
        assertEquals(29L, folders.scannedThroughSeconds("the last one"))
        assertEquals(29L, folders.scannedThroughSeconds("long over"))
    }

    /** A camera with a wrong clock. Its picture is read once, and the slips paid before that day still come in. */
    @Test
    fun `a picture dated in the future is read once and hides nothing`() = runTest {
        val ahead = "ahead" to 5_000L
        assertEquals(listOf("old", "ahead"), scan(listOf("old" to 900L, ahead)))

        now = 1_100
        assertEquals(listOf("slip"), scan(listOf("old" to 900L, "slip" to 1_050L, ahead)))
        assertEquals(emptyList(), scan(listOf("old" to 900L, "slip" to 1_050L, ahead)))

        // Its day came: it may be read once more, and then the floor is past it.
        now = 6_000
        scan(listOf(ahead))
        assertEquals(emptyList(), scan(listOf(ahead)))
        assertEquals(emptySet(), floors.apart())
    }

    @Test
    fun `a picture dated in the future that did not read is tried again`() = runTest {
        val library = listOf("ahead" to 5_000L)
        scan(library, unreadable = setOf("ahead"))

        assertEquals(listOf("ahead"), scan(library))
        assertEquals(emptyList(), scan(library))
    }

    /** Written by a version that let such a picture move the floor. */
    @Test
    fun `a floor already in the future comes back to now`() = runTest {
        now = 1_800_000_000
        folders.recordScan("camera", throughSeconds = now + 5_000, checkedAtEpochMillis = 0)

        assertEquals(listOf("slip"), scan(listOf("slip" to now)))
    }

    @Test
    fun `every folder gets an even share of the run and never less than one`() {
        assertEquals(BATCH_CAP, floors.shareFor(1))
        assertEquals(BATCH_CAP / 4, floors.shareFor(4))
        assertEquals(1, floors.shareFor(BATCH_CAP * 2))
    }

    private fun folder(id: String) = WatchedFolder(id = id, name = id, path = id, slipsRead = 0, checked = false)

    private class FakePictureMarks : PictureMarks {
        private val held = mutableMapOf<String, Set<String>>()

        override fun read(list: String) = held[list].orEmpty()

        override fun write(list: String, marks: Set<String>) {
            held[list] = marks
        }
    }

    private fun listCamera() {
        floors.listedThrough("camera", newest = 30)
        floors.handOut(
            secondsOf = mapOf("a" to 10L, "b" to 20L, "c" to 30L),
            folderOf = mapOf("a" to "camera", "b" to "camera", "c" to "camera"),
        )
    }
}
