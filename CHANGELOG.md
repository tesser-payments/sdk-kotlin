# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

### Changed

### Deprecated

### Removed

### Fixed

### Security

## [0.3.0] - 2026-12-17

### Changed

- `signStep` now requests sponsored transfers on Base, Ethereum, Polygon,
  their testnets, Tempo and Tempo Moderato. Turnkey pays the network fee.
  Keep using the same inputs and submit the returned signature as usual.
  Solana signing is unchanged.
- Upgrade all signers that use the same wallet on a network together.
  Once Tesser records the first sponsored request, it permanently rejects
  legacy signatures for that wallet on that network, even if Turnkey later
  declines the request.

## [0.2.1] - 2026-11-19

### Deprecated

- `TesserErrorDetail.uiMessage`. `ui_message` is meant for Tesser's
  dashboard, and the Tesser API will stop returning it to API-key requests on
  a date to be announced. The property stays nullable and is still parsed
  when present; after that date it will be `null`. Use `errorMessage`
  instead, and `errorCode` for logic.

## [0.2.0] - 2026-11-08

### Added

- `apiBaseUrl` is optional again and `LocalSigner(signing)` is back. Code
  written for 0.0.4 needs no change. Ethereum wallet creation now makes a
  network request: it needs outbound HTTPS (see the upgrade note), and
  `signCreateWallet` can throw `APIError`, `ConnectionError` or
  `TimeoutError` (see 0.1.0 for which are safe to retry).
- Without `apiBaseUrl`, the first Ethereum `signCreateWallet` finds the
  environment of your signing key, production or sandbox, and the signer
  remembers it for later calls. If neither environment accepts your signing
  key, the `TesserError.APIError` from production is thrown.

### Changed

- With `apiBaseUrl` set, behavior is unchanged: only that URL is used.
- Upgrading from 0.0.x: those versions made no network requests. Ethereum
  wallet creation now needs outbound HTTPS to `api.tesser.xyz`, and to
  `api-sandbox.tesser.xyz` for sandbox signing keys.

## [0.1.0] - 2026-11-08

### Added

- `LocalSigner.signStep(...)` supports `TEMPO` and `TEMPO_MODERATO`. Tesser
  completes and broadcasts the transfer and pays the network fee.
- `LocalSigner` accepts an optional `java.net.http.HttpClient`, for example
  to configure a proxy.

### Changed

- **Breaking:** `LocalSigner` requires an `apiBaseUrl`
  (`LocalSigner(signing, apiBaseUrl)`): `https://api.tesser.xyz` in
  production, `https://api-sandbox.tesser.xyz` in sandbox. It must be an
  https URL. A trailing `/` or `/v1` is removed.
- `LocalSigner.signCreateWallet(...)` for `STABLECOIN_ETHEREUM` fetches the
  request to sign from the Tesser API and checks that it matches your
  parameters before signing. The method signature and result format are
  unchanged.
- `signCreateWallet` can throw `TesserError.APIError`,
  `TesserError.ConnectionError`, and `TesserError.TimeoutError` when fetching
  the request. `ConnectionError`, `TimeoutError`, and an `APIError` with
  status 429 or 5xx are safe to retry; an `APIError` with any other 4xx
  status fails the same way on retry. A fetched request that does not match throws
  `TesserError.SigningError`, and nothing is signed.

### Removed

- **Breaking:** the `LocalSigner(signing: SigningConfig)` constructor.

## [0.0.4] - 2026-07-07

### Added
- `LocalSigner.signStep(...)` supports `ETHEREUM_SEPOLIA`
  (`TRANSACTION_TYPE_ETHEREUM`).

### Fixed
- The rebalance examples send the `{"desired": {"from", "to"}}` request body.

## [0.0.3] - 2026-05-11

### Fixed
- The rebalance examples wait for the signed step's `completed` status instead
  of `finalized`.

## [0.0.2] - 2026-05-05

### Added
- `LocalSigner.signStep(...)` for producing a stamped Turnkey
  `ACTIVITY_TYPE_SIGN_TRANSACTION_V2` payload for a Tesser rebalance step.
  Returns a `base64({body, stamp})` envelope that drops straight into
  Tesser's `/sign` request body — same calling pattern as `signCreateWallet`.
- Public types: `StepForSigning` (carries `id`, `transferId`,
  `unsignedTransaction`, `signWith`, `network`), `SignedStepResult`,
  `SignedStepResultMetadata`, and `SignStepOptions`.
- `examples/sign-rebalance-step` reference script that creates a rebalance,
  signs the step locally, and submits the signature to the Tesser API.

## [0.0.1] - 2026-05-03

### Added
- `LocalSigner.signCreateWallet(...)` for producing locally-signed
  wallet-creation payloads ready to submit to the Tesser API.
- Public types: `SigningConfig`, `WalletType`, `CreateWalletParams`,
  `SignedResult`, and a sealed `TesserError` hierarchy.
- `examples/create-wallet` reference script that performs the full OAuth
  handshake and submits a wallet-creation request against Tesser staging.

[Unreleased]: https://github.com/tesser-payments/sdk-kotlin/compare/v0.3.0...HEAD
[0.3.0]: https://github.com/tesser-payments/sdk-kotlin/compare/v0.2.1...v0.3.0
[0.2.1]: https://github.com/tesser-payments/sdk-kotlin/compare/v0.2.0...v0.2.1
[0.2.0]: https://github.com/tesser-payments/sdk-kotlin/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/tesser-payments/sdk-kotlin/compare/v0.0.4...v0.1.0
[0.0.4]: https://github.com/tesser-payments/sdk-kotlin/compare/v0.0.3...v0.0.4
[0.0.3]: https://github.com/tesser-payments/sdk-kotlin/compare/v0.0.2...v0.0.3
[0.0.2]: https://github.com/tesser-payments/sdk-kotlin/compare/v0.0.1...v0.0.2
[0.0.1]: https://github.com/tesser-payments/sdk-kotlin/releases/tag/v0.0.1
