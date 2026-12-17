package xyz.tesser.sdk.internal.signing

import xyz.tesser.sdk.error.TesserError.SigningError
import java.math.BigInteger
import java.util.HexFormat

internal data class SponsoredTransaction(
    val chainId: BigInteger,
    val to: String,
    val data: String,
    val value: BigInteger,
)

internal fun decodeSponsoredTransaction(
    unsignedTransaction: String,
    network: SponsoredNetwork,
): SponsoredTransaction {
    val transaction =
        when (network.format) {
            TransactionFormat.EIP1559 -> decodeEip1559(unsignedTransaction)
            TransactionFormat.TEMPO -> decodeTempo(unsignedTransaction)
        }
    if (transaction.chainId != BigInteger.valueOf(network.chainId)) {
        throw SigningError("Unsigned transaction chain ID does not match the step network")
    }
    return transaction
}

private fun decodeEip1559(unsignedTransaction: String): SponsoredTransaction {
    val fields = RlpItem.transactionFields(unsignedTransaction, prefix = "0x02", fieldCount = 9)
    assertValidAccessList(fields[8])
    return decodeCall(chainId = fields[0], to = fields[5], value = fields[6], data = fields[7])
}

private fun decodeTempo(unsignedTransaction: String): SponsoredTransaction {
    val fields = RlpItem.transactionFields(unsignedTransaction, prefix = "0x76", fieldCount = 13)
    assertValidAccessList(fields[5])
    assertSupportedTempoFields(fields)
    val (to, value, data) = fields[4].entries(1).single().entries(3)
    return decodeCall(chainId = fields[0], to = to, value = value, data = data)
}

private fun assertValidAccessList(accessList: RlpItem) {
    for (entry in accessList.entries()) {
        val (address, storageKeys) = entry.entries(2)
        if (address.bytes().size != 20) {
            throw SigningError("Expected a 20-byte access list address")
        }
        for (key in storageKeys.entries()) {
            if (key.bytes().size != 32) {
                throw SigningError("Expected a 32-byte access list storage key")
            }
        }
    }
}

private fun assertSupportedTempoFields(fields: List<RlpItem>) {
    val validBefore = fields[8].bytes()
    val validAfter = fields[9].bytes()
    if (validBefore.isNotEmpty() || validAfter.isNotEmpty()) {
        throw SigningError("Sponsored sends cannot preserve a Tempo validity window")
    }
    val feePayer = fields[11].bytes()
    if (feePayer.isNotEmpty() && !feePayer.contentEquals(byteArrayOf(0))) {
        throw SigningError("Expected an unsigned Tempo fee payer")
    }
    if (fields[12].entries().any()) {
        throw SigningError("Expected an empty Tempo authorization list")
    }
}

private fun decodeCall(
    chainId: RlpItem,
    to: RlpItem,
    value: RlpItem,
    data: RlpItem,
): SponsoredTransaction {
    val destination = to.bytes()
    if (destination.size != 20) {
        throw SigningError("Sponsored transactions require a 20-byte destination address")
    }
    val hex = HexFormat.of()
    return SponsoredTransaction(
        chainId = chainId.integer(),
        to = "0x${hex.formatHex(destination)}",
        data = "0x${hex.formatHex(data.bytes())}",
        value = value.integer(),
    )
}
