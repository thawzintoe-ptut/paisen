package com.ptut.expense.design

/** A number every phone works out alike from [name], whatever its case or the spaces around it. */
internal fun nameSpread(name: String): UInt = name.trim().lowercase().fnv1a().mixed()

private fun String.fnv1a(): UInt = fold(FNV_OFFSET) { hash, letter -> (hash xor letter.code.toUInt()) * FNV_PRIME }

/** Murmur3's last step: without it, names that differ in one letter land on neighbouring pictures. */
private fun UInt.mixed(): UInt {
    val first = (this xor (this shr 16)) * MIX_FIRST
    val second = (first xor (first shr 13)) * MIX_SECOND
    return second xor (second shr 16)
}

private const val FNV_OFFSET = 2_166_136_261u
private const val FNV_PRIME = 16_777_619u
private const val MIX_FIRST = 0x85EBCA6Bu
private const val MIX_SECOND = 0xC2B2AE35u
