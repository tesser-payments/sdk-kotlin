package xyz.tesser.sdk.internal.signing

import xyz.tesser.sdk.error.TesserError.SigningError
import java.math.BigInteger
import java.nio.ByteBuffer
import java.util.HexFormat

internal class RlpItem private constructor(
    private val isList: Boolean,
    private val payload: ByteBuffer,
) {
    fun bytes(): ByteArray {
        if (isList) {
            throw SigningError("Expected an RLP byte string")
        }
        return ByteArray(payload.remaining()).also { payload.slice().get(it) }
    }

    fun integer(): BigInteger {
        val bytes = bytes()
        if (bytes.isEmpty()) {
            return BigInteger.ZERO
        }
        if (bytes.size > 32 || bytes[0] == 0.toByte()) {
            throw SigningError("Invalid unsigned integer in transaction")
        }
        return BigInteger(1, bytes)
    }

    fun entries(): Sequence<RlpItem> {
        if (!isList) {
            throw SigningError("Expected an RLP list")
        }
        return sequence {
            val input = payload.slice()
            while (input.hasRemaining()) {
                yield(readItem(input))
            }
        }
    }

    fun entries(count: Int): List<RlpItem> {
        val items = entries().take(count + 1).toList()
        if (items.size != count) {
            throw SigningError("Expected exactly $count RLP entries")
        }
        return items
    }

    companion object {
        fun transactionFields(
            unsignedTransaction: String,
            prefix: String,
            fieldCount: Int,
        ): List<RlpItem> {
            if (!unsignedTransaction.startsWith(prefix)) {
                throw SigningError("Expected a $prefix unsigned transaction")
            }
            val bytes =
                try {
                    HexFormat.of().parseHex(unsignedTransaction, prefix.length, unsignedTransaction.length)
                } catch (e: IllegalArgumentException) {
                    throw SigningError("Expected a 0x-prefixed hex transaction", e)
                }
            val input = ByteBuffer.wrap(bytes)
            val transaction = readItem(input)
            if (input.hasRemaining()) {
                throw SigningError("Unsigned transaction has trailing bytes")
            }
            return transaction.entries(fieldCount)
        }

        private fun readItem(input: ByteBuffer): RlpItem {
            if (!input.hasRemaining()) {
                throw SigningError("Unsigned transaction ends unexpectedly")
            }
            val prefix = input.get().toInt() and 0xff
            if (prefix < 0x80) {
                return RlpItem(false, input.slice(input.position() - 1, 1))
            }
            val isList = prefix >= 0xc0
            var length = prefix - 0x80
            if (isList) {
                length = prefix - 0xc0
            }
            if (length > 55) {
                length = readLongLength(input, length - 55)
            }
            if (length > input.remaining()) {
                throw SigningError("Unsigned transaction has a truncated RLP item")
            }
            val payload = input.slice(input.position(), length)
            input.position(input.position() + length)
            if (!isList && length == 1 && (payload.get(0).toInt() and 0xff) < 0x80) {
                throw SigningError("Non-canonical RLP byte string")
            }
            return RlpItem(isList, payload)
        }

        private fun readLongLength(
            input: ByteBuffer,
            size: Int,
        ): Int {
            if (size > Int.SIZE_BYTES || size > input.remaining() || input.get(input.position()) == 0.toByte()) {
                throw SigningError("Invalid RLP length")
            }
            var length = 0L
            repeat(size) {
                length = (length shl 8) or (input.get().toLong() and 0xff)
            }
            if (length < 56 || length > input.remaining()) {
                throw SigningError("Invalid RLP payload size")
            }
            return length.toInt()
        }
    }
}
