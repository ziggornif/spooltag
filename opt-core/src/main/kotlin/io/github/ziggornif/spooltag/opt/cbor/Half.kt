package io.github.ziggornif.spooltag.opt.cbor

object Half {
    fun toHalfBits(d: Double): Int {
        val sign = ((d.toRawBits() ushr 48) and 0x8000).toInt()
        val magnitude = kotlin.math.abs(d)
        if (magnitude.isNaN()) return 0x7e00
        if (magnitude >= 65520.0) return sign or 0x7c00

        val exponent = Math.getExponent(magnitude)
        // Round directly from double to avoid double rounding through float.
        if (exponent < -14) {
            return sign or Math.rint(Math.scalb(magnitude, 24)).toInt()
        }
        val significand = Math.rint(Math.scalb(magnitude, 10 - exponent)).toInt()
        return sign or (((exponent + 15) shl 10) + significand - 1024)
    }

    fun fromHalfBits(bits: Int): Double {
        val fraction = bits and 0x3ff
        val magnitude = when (val exponent = (bits ushr 10) and 0x1f) {
            0 -> Math.scalb(fraction.toDouble(), -24)
            31 -> if (fraction == 0) Double.POSITIVE_INFINITY else Double.NaN
            else -> Math.scalb((1024 + fraction).toDouble(), exponent - 25)
        }
        return if (bits and 0x8000 == 0) magnitude else -magnitude
    }
}
