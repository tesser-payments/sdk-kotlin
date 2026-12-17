package xyz.tesser.sdk.internal.signing

import xyz.tesser.sdk.error.TesserError

internal const val SOLANA = "SOLANA"

internal enum class TransactionFormat {
    EIP1559,
    TEMPO,
}

internal enum class SponsoredNetwork(val chainId: Long, val format: TransactionFormat) {
    BASE(8453, TransactionFormat.EIP1559),
    BASE_SEPOLIA(84532, TransactionFormat.EIP1559),
    ETHEREUM(1, TransactionFormat.EIP1559),
    ETHEREUM_SEPOLIA(11155111, TransactionFormat.EIP1559),
    POLYGON(137, TransactionFormat.EIP1559),
    POLYGON_AMOY(80002, TransactionFormat.EIP1559),
    TEMPO(4217, TransactionFormat.TEMPO),
    TEMPO_MODERATO(42431, TransactionFormat.TEMPO),
}

internal fun resolveSponsoredNetwork(network: String): SponsoredNetwork {
    SponsoredNetwork.entries.firstOrNull { it.name == network }?.let { return it }
    val supported = (SponsoredNetwork.entries.map { it.name } + SOLANA).sorted()
    throw TesserError.ConfigError(
        "Unsupported network for step signing: '$network'. Supported networks: ${supported.joinToString()}.",
    )
}
