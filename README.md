# Tesser Kotlin SDK

Kotlin SDK for the [Tesser API](https://docs.tesser.xyz). Produces locally-signed
payloads (wallet creation, rebalance step signing) ready to submit to the
Tesser API. Targets JVM 17+ and Kotlin 2.0+.

## Install

**Gradle (Kotlin DSL):**

```kotlin
dependencies {
    implementation("xyz.tesser:sdk:0.2.1")
}
```

**Maven:**

```xml
<dependency>
    <groupId>xyz.tesser</groupId>
    <artifactId>sdk</artifactId>
    <version>0.2.1</version>
</dependency>
```

Published on [Maven Central](https://central.sonatype.com/artifact/xyz.tesser/sdk).

## Quick start

```kotlin
import kotlinx.coroutines.runBlocking
import xyz.tesser.sdk.CreateWalletParams
import xyz.tesser.sdk.LocalSigner
import xyz.tesser.sdk.SigningConfig
import xyz.tesser.sdk.WalletType

fun main() = runBlocking {
  val signer = LocalSigner(
    SigningConfig(
      publicKey  = System.getenv("SIGNING_PUBLIC_KEY"),
      privateKey = System.getenv("SIGNING_PRIVATE_KEY"),
      enclaveId  = System.getenv("SIGNING_ENCLAVE_ID"),
    ),
  )

  val signed = signer.signCreateWallet(
    CreateWalletParams(name = "My wallet", type = WalletType.STABLECOIN_ETHEREUM),
  )

  // Pass `signed.signature` straight into Tesser's POST /v1/accounts/wallets body:
  //   { "signature": signed.signature,
  //     "name": "My wallet",
  //     "type": "stablecoin_ethereum",
  //     "is_managed": true }
  println(signed.signature)
}
```

For runnable end-to-end scripts, see [`examples/create-wallet`](./examples/create-wallet)
(wallet creation), [`examples/sign-rebalance-step-webhooks`](./examples/sign-rebalance-step-webhooks)
(rebalance step signing driven by Tesser webhooks), and
[`examples/sign-rebalance-step-polling`](./examples/sign-rebalance-step-polling)
(same flow, polling-based — use this while webhook delivery is unreliable).
Each example's README walks through env setup, the runtime sequence, and
troubleshooting.

## Set the API URL (optional)

You don't need to set anything. `LocalSigner(signing)` works with production
and sandbox signing keys.

Setting `apiBaseUrl` only helps on sandbox. Without it, the first Ethereum
`signCreateWallet` of each signer calls production first, which rejects a
sandbox key, and then calls sandbox. With `apiBaseUrl` set to sandbox, the
signer skips that extra call, so wallet creation is faster. In production,
leave it unset: production is already tried first.

```kotlin
val signer = LocalSigner(
  SigningConfig(
    publicKey  = System.getenv("SIGNING_PUBLIC_KEY"),
    privateKey = System.getenv("SIGNING_PRIVATE_KEY"),
    enclaveId  = System.getenv("SIGNING_ENCLAVE_ID"),
  ),
  apiBaseUrl = "https://api-sandbox.tesser.xyz",
)
```

- Only Ethereum `signCreateWallet` calls the Tesser API. `signStep` makes no
  network calls, so this setting does not affect it.
- When set, only this URL is used, with no fallback. It must match the
  environment of your signing key.
- Also set it if your network allows only one Tesser host.

## What's included

- `LocalSigner(signing)` works with production and sandbox signing keys.
  See [Set the API URL (optional)](#set-the-api-url-optional).
  Send your own API requests to the environment of your signing key.
  An optional `java.net.http.HttpClient` can be passed to configure a proxy.
- `LocalSigner.signCreateWallet(...)` signs a wallet-creation request. For
  `STABLECOIN_ETHEREUM`, it first fetches the request to sign from the Tesser
  API and checks that it matches your parameters. The private key never leaves
  the JVM.
- `LocalSigner.signStep(...)` authorizes a [sponsored transfer](#sponsored-transfers)
  or a Solana transaction using the step from `step.signature_requested`.
  For a rebalance, submit the returned `signature` to
  `POST /v1/treasury/rebalances/{transferId}/steps/{stepId}/sign`.
- Three wallet types: `STABLECOIN_ETHEREUM`, `STABLECOIN_SOLANA`, and
  `STABLECOIN_STELLAR`. Tesser currently supports managed wallets for
  `STABLECOIN_ETHEREUM` only.
- Sealed `TesserError` hierarchy. The constructor throws
  `IllegalArgumentException` for blank keys or an invalid `apiBaseUrl`, if
  set. The signer throws `ConfigError` for an unknown wallet type and
  `SigningError` for any signing failure or a fetched request that does not
  match your parameters. Fetching the request can throw `APIError`, `ConnectionError`, or `TimeoutError`.
  `ConnectionError`, `TimeoutError`, and an `APIError` with status 429 or 5xx
  are safe to retry; an `APIError` with any other 4xx status fails the same
  way on retry. Without `apiBaseUrl`, if neither environment accepts your
  signing key, the `APIError` from production is thrown.

## Sponsored transfers

This feature is available in the local build. The published version
`0.2.1` in the installation examples still uses legacy signing.

Pass the step's `unsigned_transaction`, wallet address and network to
`LocalSigner.signStep` as usual. The network determines which format to use.

| Transaction | Networks |
| --- | --- |
| EIP-1559 (`0x02`) | `BASE`, `BASE_SEPOLIA`, `ETHEREUM`, `ETHEREUM_SEPOLIA`, `POLYGON`, `POLYGON_AMOY` |
| Tempo (`0x76`) | `TEMPO`, `TEMPO_MODERATO` |

The SDK checks the chain and signs a request to execute one call with the
original destination, data and value. Your application submits the returned
`signature` to Tesser. Tesser checks the call and forwards the request to
Turnkey, which chooses the nonce and gas settings, broadcasts the transaction
and pays the network fee.

**Upgrade all signers that share a wallet on a network together.** Once
Tesser records the first sponsored request for that wallet on that network,
it permanently rejects new legacy signatures there. This takes effect
before Turnkey responds.

On `SOLANA`, the SDK still signs the original transaction. A sponsored transaction
must have a destination and a valid access list. Tempo transactions must
contain exactly one call and no validity window because the sponsored
request cannot preserve a time limit.

The suspending call throws `TesserError.ConfigError` for an unknown network
and `TesserError.SigningError` for a chain mismatch or invalid transaction.

## Contributing

Building, testing, lint, binary compatibility checks, and the release runbook
live in [CONTRIBUTING.md](./CONTRIBUTING.md).

## License

[Apache 2.0](./LICENSE).
