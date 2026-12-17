package xyz.tesser.sdk.internal.signing

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldMatch
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import xyz.tesser.sdk.LocalSigner
import xyz.tesser.sdk.SigningConfig
import xyz.tesser.sdk.StepForSigning
import xyz.tesser.sdk.error.TesserError
import java.util.Base64

class SignStepActivityTest {
    private val signing =
        SigningConfig(
            publicKey = "036b17d1f2e12c4247f8bce6e563a440f277037d812deb33a0f4a13945d898c296",
            privateKey = "0".repeat(63) + "1",
            enclaveId = "org_test_step",
        )
    private val httpClient = StubHttpClient.failingWith(AssertionError("Step signing must stay local"))
    private val signer = LocalSigner(signing, httpClient = httpClient)
    private val shared = loadFixtures("sponsored-signing.json")
    private val additional = loadFixtures("sponsored-signing-jvm.json")

    private fun loadFixtures(name: String): JsonObject {
        val contents = javaClass.getResource("/fixtures/$name")!!.readText()
        return Json.parseToJsonElement(contents).jsonObject
    }

    private fun cases(group: String): List<JsonObject> =
        (shared.getValue(group).jsonArray + additional.getValue(group).jsonArray).map { it.jsonObject }

    private fun step(fixture: JsonObject) =
        StepForSigning(
            id = "step_abc",
            transferId = "reb_123",
            unsignedTransaction = fixture.getValue("unsignedTransaction").jsonPrimitive.content,
            signWith = "0x34826A8579512E428f57A0B1d5a803A09324c53c",
            network = fixture.getValue("network").jsonPrimitive.content,
        )

    @TestFactory
    fun `signs one sponsored call on each supported chain`(): List<DynamicTest> =
        cases("valid").map { fixture ->
            val step = step(fixture)
            val description = fixture["description"]?.jsonPrimitive?.content ?: step.network
            DynamicTest.dynamicTest(description) {
                runTest {
                    assertSponsoredCall(signing, step, fixture)
                }
            }
        }

    @Test
    fun `the same transaction uses each signer's key, organization and wallet`() =
        runTest {
            val fixture = shared.getValue("valid").jsonArray.first().jsonObject
            val original = step(fixture)
            val otherSigning =
                SigningConfig(
                    publicKey = "037cf27b188d034f7e8a52380304b51ac3c08969e277f21b35a60b48fc47669978",
                    privateKey = "0".repeat(63) + "2",
                    enclaveId = "org_other",
                )
            val otherStep = original.copy(signWith = "0x1111111111111111111111111111111111111111")
            assertSponsoredCall(signing, original, fixture)
            assertSponsoredCall(otherSigning, otherStep, fixture)
        }

    private suspend fun assertSponsoredCall(
        config: SigningConfig,
        step: StepForSigning,
        fixture: JsonObject,
    ) {
        val parameters =
            buildJsonObject {
                put("from", step.signWith)
                put("caip2", fixture.getValue("caip2"))
                put("sponsor", true)
                put("calls", JsonArray(listOf(fixture.getValue("call"))))
            }
        assertSignedBody(step, "ACTIVITY_TYPE_ETH_SEND_TRANSACTION_V2", parameters, config)
    }

    @TestFactory
    fun `rejects invalid sponsored transactions with SigningError`(): List<DynamicTest> =
        cases("invalid").map { fixture ->
            DynamicTest.dynamicTest(fixture.getValue("description").jsonPrimitive.content) {
                runTest {
                    shouldThrow<TesserError.SigningError> { signer.signStep(step(fixture)) }
                }
            }
        }

    @Test
    fun `keeps the full unsigned 256-bit value and normalizes hex`() =
        runTest {
            val transaction = "0x02F83E018080808094112233445566778899AABBCCDDEEFF0011223344A0" + "FF".repeat(32) + "8180C0"
            val step =
                StepForSigning(
                    id = "step_abc",
                    transferId = "reb_123",
                    unsignedTransaction = transaction,
                    signWith = "0x34826A8579512E428f57A0B1d5a803A09324c53c",
                    network = "ETHEREUM",
                )
            val result = signer.signStep(step)
            result.unsignedTransaction shouldBe transaction
            val parameters = Json.parseToJsonElement(result.metadata.body).jsonObject.getValue("parameters").jsonObject
            val call = parameters.getValue("calls").jsonArray.single().jsonObject
            call.getValue("to").jsonPrimitive.content shouldBe "0x112233445566778899aabbccddeeff0011223344"
            call.getValue("value") shouldBe JsonPrimitive("115792089237316195423570985008687907853269984665640564039457584007913129639935")
            call.getValue("data").jsonPrimitive.content shouldBe "0x80"
        }

    @Test
    fun `signs the original Solana transaction`() =
        runTest {
            val step =
                StepForSigning(
                    id = "step_abc",
                    transferId = "reb_123",
                    unsignedTransaction = "0xdeadbeef",
                    signWith = "11111111111111111111111111111111",
                    network = "SOLANA",
                )
            val parameters =
                buildJsonObject {
                    put("signWith", step.signWith)
                    put("unsignedTransaction", step.unsignedTransaction)
                    put("type", "TRANSACTION_TYPE_SOLANA")
                }
            assertSignedBody(step, "ACTIVITY_TYPE_SIGN_TRANSACTION_V2", parameters, signing)
        }

    @Test
    fun `unsupported networks fail before transaction decoding`() =
        runTest {
            for (network in listOf("MARS_TESTNET", "STELLAR", "base_sepolia")) {
                val step =
                    StepForSigning(
                        id = "step_abc",
                        transferId = "reb_123",
                        unsignedTransaction = "0x00",
                        signWith = "0xabc",
                        network = network,
                    )
                shouldThrow<TesserError.ConfigError> { signer.signStep(step) }
            }
        }

    private suspend fun assertSignedBody(
        step: StepForSigning,
        type: String,
        parameters: JsonObject,
        config: SigningConfig,
    ) {
        val localSigner = LocalSigner(config, httpClient = httpClient)
        val startedAt = System.currentTimeMillis()
        val result = localSigner.signStep(step)
        val finishedAt = System.currentTimeMillis()
        result.unsignedTransaction shouldBe step.unsignedTransaction
        val metadata = result.metadata
        val envelope = Json.parseToJsonElement(Base64.getDecoder().decode(result.signature).decodeToString())
        envelope shouldBe
            buildJsonObject {
                put("body", metadata.body)
                put("stamp", metadata.stampHeaderValue)
            }
        metadata.stampHeaderName shouldBe "X-Stamp"
        assertValidStamp(metadata.body, metadata.stampHeaderValue, config.publicKey)

        val body = Json.parseToJsonElement(metadata.body).jsonObject
        val timestamp = body.getValue("timestampMs").jsonPrimitive.content
        timestamp shouldMatch Regex("[1-9][0-9]+")
        (timestamp.toLong() in startedAt..finishedAt) shouldBe true
        body shouldBe
            buildJsonObject {
                put("type", type)
                put("timestampMs", timestamp)
                put("organizationId", config.enclaveId)
                put("parameters", parameters)
            }
    }
}
