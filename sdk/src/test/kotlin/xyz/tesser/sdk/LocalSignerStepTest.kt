package xyz.tesser.sdk

import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Test
import xyz.tesser.sdk.internal.signing.Stamp
import xyz.tesser.sdk.internal.signing.StampResult
import xyz.tesser.sdk.internal.signing.createDefaultHttpClient
import java.util.Base64

class LocalSignerStepTest {
    private val cfg =
        SigningConfig(
            publicKey = "02".repeat(33),
            privateKey = "01".repeat(32),
            enclaveId = "org_local_signer_step_test",
        )

    private val step =
        StepForSigning(
            id = "step_abc",
            transferId = "reb_123",
            unsignedTransaction = "0x02ea82210507830f4240831e8480830186a094222222222222222222222222222222222222222280821234c0",
            signWith = "0xb909cbe4a348754b17b474df9f12ab8842020165",
            network = "BASE",
        )

    private fun stubStamp(): Stamp =
        mockk<Stamp>().also {
            coEvery { it.stamp(any(), any()) } returns StampResult("X-Stamp", "STAMP_VALUE")
        }

    @Test
    fun `signStep returns a non-empty base64 signature`() =
        runTest {
            val signer = LocalSigner(cfg, "https://api.tesser.xyz", createDefaultHttpClient(), stubStamp())
            val result = signer.signStep(step)
            result.signature.isNotBlank() shouldBe true
            result.metadata.stampHeaderValue shouldBe "STAMP_VALUE"
        }

    @Test
    fun `signStep authorizes a sponsored call from the step address`() =
        runTest {
            val signer = LocalSigner(cfg, "https://api.tesser.xyz", createDefaultHttpClient(), stubStamp())
            val result = signer.signStep(step)
            val composite = String(Base64.getDecoder().decode(result.signature))
            val body = Json.parseToJsonElement(composite).jsonObject["body"]!!.jsonPrimitive.content
            body shouldContain "ACTIVITY_TYPE_ETH_SEND_TRANSACTION_V2"
            body shouldContain "eip155:8453"
            body shouldContain step.signWith
        }

    @Test
    fun `signStep echoes the unsignedTransaction back on the result`() =
        runTest {
            val signer = LocalSigner(cfg, "https://api.tesser.xyz", createDefaultHttpClient(), stubStamp())
            val result = signer.signStep(step)
            result.unsignedTransaction shouldBe step.unsignedTransaction
        }

    @Test
    fun `signStep accepts default SignStepOptions`() =
        runTest {
            val signer = LocalSigner(cfg, "https://api.tesser.xyz", createDefaultHttpClient(), stubStamp())
            // No `opts` argument; default ctor should be used.
            signer.signStep(step)
        }
}
