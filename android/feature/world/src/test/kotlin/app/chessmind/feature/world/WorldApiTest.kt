package app.chessmind.feature.world

import app.chessmind.chess.bot.Candidate
import app.chessmind.chess.uci.UciScore
import app.chessmind.data.GameRecord
import app.chessmind.data.WorldStore
import app.chessmind.model.CoachLevel
import app.chessmind.model.UserPreferences
import app.chessmind.review.FileReviewStore
import app.chessmind.review.ReviewService
import app.chessmind.testing.FakeAiCoach
import app.chessmind.testing.FakeEngineGateway
import app.chessmind.testing.FakeGameRepository
import app.chessmind.testing.FakeUserPreferencesRepository
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorldApiTest {
    @get:Rule val tmp = TemporaryFolder()

    private val engine = FakeEngineGateway()
    private val games = FakeGameRepository()
    private val prefs = FakeUserPreferencesRepository()
    private val store = object : WorldStore {
        var state: String? = null
        override suspend fun load() = state
        override suspend fun save(state: String) { this.state = state }
        override suspend fun clear() { state = null }
    }
    private val news = mutableListOf<String>()

    private fun api(ai: Boolean = false): WorldApi {
        val reviews = FileReviewStore(File(tmp.root, "reviews"), Dispatchers.IO)
        return WorldApi(engine, games, ReviewService(reviews, games, engine, CoroutineScope(Dispatchers.Default)), reviews, prefs, store, FakeAiCoach(ai))
    }

    private fun WorldApi.ask(message: String): JsonObject? = runBlocking {
        answer(Json.parseToJsonElement(message).jsonObject) { name, _ -> synchronized(news) { news += name } }
    }

    private val id = "0b7f5f0e-6c0e-4f1c-9a53-0a3c1f0f2f11"
    private val scholarsMate = """["e2e4","e7e5","f1c4","b8c6","d1h5","g8f6","h5f7"]"""

    @Test
    fun aFirstVisitStartsUnratedAndUnasked() {
        val r = api().ask("""{"id":1,"op":"boot"}""")!!["r"]!!.jsonObject
        assertFalse(r["onboarded"]!!.jsonPrimitive.boolean)
        assertEquals(JsonNull, r["save"])
        assertEquals(1, r["voice"]!!.jsonPrimitive.int)
        assertFalse(r["skills"]!!.jsonObject["ready"]!!.jsonPrimitive.boolean)
        assertFalse(r["ai"]!!.jsonPrimitive.boolean)
    }

    @Test
    fun theOnboardingAnswerSetsTheStartingRating() {
        val api = api()
        assertEquals(900, api.ask("""{"id":1,"op":"onboard","experience":"CASUAL"}""")!!["r"]!!.jsonPrimitive.int)
        assertTrue(prefs.state.value.onboardingComplete)
        assertEquals(900, api.ask("""{"id":2,"op":"boot"}""")!!["r"]!!.jsonObject["rating"]!!.jsonPrimitive.int)
    }

    @Test
    fun whatThePageSavesComesBackAndSettingsAreShared() {
        val api = api()
        assertNull(api.ask("""{"id":0,"op":"save","state":"{\"coins\":7}"}"""))
        assertNull(api.ask("""{"id":0,"op":"prefs","voice":2,"sound":false,"haptics":false}"""))
        val r = api.ask("""{"id":1,"op":"boot"}""")!!["r"]!!.jsonObject
        assertEquals("""{"coins":7}""", r["save"]!!.jsonPrimitive.content)
        assertEquals(UserPreferences(coachLevel = CoachLevel.DIRECT, moveSounds = false, haptics = false), prefs.state.value)
    }

    @Test
    fun aGameIsKeptWhileItGoesOnAndListedWhenItEnds() {
        val api = api()
        api.ask("""{"id":1,"op":"game","game":{"id":"$id","opponent":"marco","side":"w","at":5,"moves":["e2e4","e7e5"],"hints":1}}""")
        val open = api.ask("""{"id":2,"op":"boot"}""")!!["r"]!!.jsonObject["open"]!!.jsonArray.single().jsonObject
        assertEquals(id, open["id"]!!.jsonPrimitive.content)
        // Values that happen to be the default have to be there too: the page would take a missing "coached" for a rated game.
        assertTrue(open["coached"]!!.jsonPrimitive.boolean)
        assertEquals(0, open["held"]!!.jsonPrimitive.int)
        api.ask("""{"id":3,"op":"game","game":{"id":"$id","opponent":"marco","side":"w","at":5,"moves":$scholarsMate,"result":"1-0","end":"CHECKMATE"}}""")
        val g = api.ask("""{"id":4,"op":"games"}""")!!["r"]!!.jsonArray.single().jsonObject
        assertEquals(1, g["r"]!!.jsonPrimitive.int)
        assertEquals(GameRecord.Outcome.WIN, games.saved.value.getValue(id).outcome)
    }

    @Test
    fun aRecordThatBreaksTheRulesIsRefused() {
        val api = api()
        assertEquals("Bad game", api.ask("""{"id":1,"op":"game","game":{"id":"$id","opponent":"marco","side":"w","at":5,"moves":["e2e5"]}}""")!!["e"]!!.jsonPrimitive.content)
        assertEquals("Bad game id", api.ask("""{"id":1,"op":"game","game":{"id":"../../x","opponent":"marco","side":"w","at":5,"moves":["e2e4"]}}""")!!["e"]!!.jsonPrimitive.content)
        assertTrue(games.saved.value.isEmpty())
    }

    @Test
    fun aFinishedPositionHasNoLines() {
        val mate = "r1bqkb1r/pppp1Qpp/2n2n2/4p3/2B1P3/8/PPPP1PPP/RNB1K1NR b KQkq - 0 4"
        assertTrue(api().ask("""{"id":1,"op":"search","fen":"$mate"}""")!!["r"]!!.jsonArray.isEmpty())
    }

    @Test
    fun aReviewIsMadeOnceAndGivesALinePerPosition() {
        val api = api()
        engine.respond = { g -> g.position.legalMoves().take(2).mapIndexed { i, m -> Candidate(m, UciScore.Cp(20 - i), i + 1, listOf(m)) } }
        api.ask("""{"id":1,"op":"game","game":{"id":"$id","opponent":"ada","side":"w","at":5,"moves":$scholarsMate,"result":"1-0","end":"CHECKMATE"}}""")
        val r = api.ask("""{"id":2,"op":"review","game":"$id"}""")!!["r"]!!.jsonArray
        assertEquals(8, r.size)
        assertEquals(20, r[0].jsonArray.single().jsonObject["cp"]!!.jsonPrimitive.int)
        assertTrue(r.last().jsonArray.isEmpty())
        assertTrue("review" in news)
    }

    @Test
    fun withoutAnAiRouteThePageIsToldPlainly() {
        val q = """{"id":1,"op":"ai","kind":"ask","fen":"","side":"White","level":"Guided","facts":["Nd4 loses a knight."],"moves":["Nd4"],"q":"why?"}"""
        assertEquals("The AI coach isn’t available here.", api().ask(q)!!["e"]!!.jsonPrimitive.content)
        assertTrue(api(ai = true).ask(q)!!.containsKey("r"))
    }

    @Test
    fun nonsenseIsAnsweredNotThrown() {
        val api = api()
        assertEquals("Unknown request", api.ask("""{"id":1,"op":"format"}""")!!["e"]!!.jsonPrimitive.content)
        assertEquals("Bad position", api.ask("""{"id":1,"op":"search","fen":"nope"}""")!!["e"]!!.jsonPrimitive.content)
        assertEquals("Unknown opponent", api.ask("""{"id":1,"op":"pick","style":"kasparov","start":"","moves":[]}""")!!["e"]!!.jsonPrimitive.content)
    }
}
