package app.simpletag.game.vision

import java.nio.ByteBuffer
import java.util.Base64
import kotlin.math.abs

internal object Vision {
    init { System.loadLibrary("simpletag") }
    @Synchronized external fun extract(pixels: IntArray, output: FloatArray)
}

internal enum class Method { PATCH }

// Fixed wire size. Never accept an arbitrary encoded image from a peer.
internal class Sample(val features: FloatArray, val thumbnail: ByteArray) {
    init {
        require(features.size == 32 && thumbnail.size == 512)
        require(features.all { it.isFinite() && it >= 0 } && features[29] < 180 &&
            features[31] <= 26 && features[30] <= 1 && features[27] <= 1 && features[28] <= 1)
        require(abs((0..26).sumOf { features[it].toDouble() } - 1) < .001)
    }

    fun encode(): String {
        val bytes = ByteBuffer.allocate(640)
        features.forEach { bytes.putFloat(it) }
        return Base64.getEncoder().encodeToString(bytes.put(thumbnail).array())
    }

    override fun equals(other: Any?) = other is Sample && features.contentEquals(other.features) &&
        thumbnail.contentEquals(other.thumbnail)
    override fun hashCode() = features.contentHashCode()
}

internal data class Profile(val method: Method, val samples: List<Sample>) {
    init {
        require(samples.size in 1..5 && samples.all { usable(method, it.features) })
    }
    fun encode() = method.name + "," + samples.joinToString(",") { it.encode() }

    fun conflicts(other: Profile) = samples.any { a -> other.samples.any { b ->
        val x = a.features
        val y = b.features
        minOf(x[30], y[30]) >= .53f && hueGap(x, y) <= 14
    } }

    companion object {
        fun decode(value: String): Profile {
            require(value.length <= 4300)
            val fields = value.split(',')
            require(fields.size in 2..6)
            return Profile(Method.valueOf(fields.first()), fields.drop(1).map {
                val bytes = Base64.getDecoder().decode(it)
                require(bytes.size == 640)
                val buffer = ByteBuffer.wrap(bytes)
                Sample(FloatArray(32) { buffer.float }, ByteArray(512).also { buffer.get(it) })
            })
        }

        fun usable(method: Method, f: FloatArray) = when (method) {
            Method.PATCH -> f[30] >= .72f
        }
    }
}

private fun hueGap(a: FloatArray, b: FloatArray): Float {
    val d = abs(a[29] - b[29])
    return minOf(d, 180 - d)
}

private fun score(a: FloatArray, b: FloatArray, core: FloatArray): Float {
    val label = core[31]
    val gap = abs(a[29] - label * 7.5f)
    if (label >= 24 || minOf(gap, 180 - gap) > 12) return 0f
    if (b[30] < .60f || core[30] < .65f || hueGap(a, core) > 9) return 0f
    return 1f - hueGap(a, b) / 32f
}

internal data class Target(val name: String, val profile: Profile)

internal class Matcher {
    private val field = FloatArray(32)
    private val core = FloatArray(32)
    private var timestamp = -1L
    private var available = false

    @Synchronized fun update(time: Long, pixels: IntArray, center: IntArray) {
        available = false
        if (time <= timestamp) return
        Vision.extract(pixels, field)
        Vision.extract(center, core)
        timestamp = time
        available = true
    }

    @Synchronized fun identify(now: Long, targets: List<Target>, shot: Boolean = false): String? {
        if (!available || now - timestamp !in 0L..150_000_000L) return null
        var first = 0f
        var second = 0f
        var name: String? = null
        for (target in targets) {
            val profile = target.profile
            var best = 0f
            for (sample in profile.samples) {
                val f = sample.features
                val value = score(f, field, core)
                // A patterned surround cannot establish a hit through a covered center.
                if (shot && hueGap(f, core) > 6) continue
                best = maxOf(best, value)
            }
            if (best > first) {
                second = first
                first = best
                name = target.name
            } else second = maxOf(second, best)
        }
        return name.takeIf { first >= .73f && first - second >= .12f }
    }
}
