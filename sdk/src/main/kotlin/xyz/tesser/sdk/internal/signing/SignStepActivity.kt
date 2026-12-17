package xyz.tesser.sdk.internal.signing

import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import xyz.tesser.sdk.SignStepOptions
import xyz.tesser.sdk.SignedStepResult
import xyz.tesser.sdk.SignedStepResultMetadata
import xyz.tesser.sdk.SigningConfig
import xyz.tesser.sdk.StepForSigning
import java.util.Base64

internal suspend fun signStepInternal(
    signing: SigningConfig,
    step: StepForSigning,
    @Suppress("UNUSED_PARAMETER") opts: SignStepOptions,
    stamp: Stamp,
): SignedStepResult {
    val body = buildStepBody(signing, step)
    val stamped = stamp.stamp(signing, body)

    val composite =
        buildJsonObject {
            put("body", body)
            put("stamp", stamped.stampHeaderValue)
        }.toString()

    val signature = Base64.getEncoder().encodeToString(composite.toByteArray(Charsets.UTF_8))

    return SignedStepResult(
        signature = signature,
        unsignedTransaction = step.unsignedTransaction,
        metadata =
            SignedStepResultMetadata(
                stampHeaderName = stamped.stampHeaderName,
                stampHeaderValue = stamped.stampHeaderValue,
                body = body,
            ),
    )
}

private fun buildStepBody(
    signing: SigningConfig,
    step: StepForSigning,
): String {
    if (step.network == SOLANA) {
        return buildJsonObject {
            put("type", "ACTIVITY_TYPE_SIGN_TRANSACTION_V2")
            put("timestampMs", System.currentTimeMillis().toString())
            put("organizationId", signing.enclaveId)
            putJsonObject("parameters") {
                put("signWith", step.signWith)
                put("unsignedTransaction", step.unsignedTransaction)
                put("type", "TRANSACTION_TYPE_SOLANA")
            }
        }.toString()
    }

    val network = resolveSponsoredNetwork(step.network)
    val transaction = decodeSponsoredTransaction(step.unsignedTransaction, network)
    return buildJsonObject {
        put("type", "ACTIVITY_TYPE_ETH_SEND_TRANSACTION_V2")
        put("timestampMs", System.currentTimeMillis().toString())
        put("organizationId", signing.enclaveId)
        putJsonObject("parameters") {
            put("from", step.signWith)
            put("caip2", "eip155:${transaction.chainId}")
            put("sponsor", true)
            putJsonArray("calls") {
                addJsonObject {
                    put("to", transaction.to)
                    put("data", transaction.data)
                    if (transaction.value.signum() != 0) {
                        put("value", transaction.value.toString())
                    }
                }
            }
        }
    }.toString()
}
