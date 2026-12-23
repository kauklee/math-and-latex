package com.mathdesign.app

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.LongBuffer

/** Local encoder/decoder inference. A model instance is used by one worker at a time. */
internal class FormulaModel(
    private val buffers: List<ByteBuffer>,
    private val vocabulary: List<String>
) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val sessions: List<OrtSession>

    init {
        require(buffers.size == 3)
        val opened = mutableListOf<OrtSession>()
        try {
            OrtSession.SessionOptions().use { options ->
                options.setIntraOpNumThreads(2)
                options.setInterOpNumThreads(1)
                options.setCPUArenaAllocator(false)
                options.setMemoryPatternOptimization(false)
                buffers.forEach { opened.add(env.createSession(it, options)) }
            }
            sessions = opened
        } catch (error: Throwable) {
            opened.forEach { it.close() }
            throw error
        }
    }

    private fun imageTensor(image: FormulaPixels): OnnxTensor =
        OnnxTensor.createTensor(env, FloatBuffer.wrap(image.normalized()),
            longArrayOf(1, 1, image.height.toLong(), image.width.toLong()))

    private fun argmax(values: FloatBuffer): Int {
        require(values.hasRemaining())
        var best = 0
        var score = Float.NEGATIVE_INFINITY
        for (i in 0 until values.remaining()) {
            val value = values.get(i)
            if (value > score) { score = value; best = i }
        }
        return best
    }

    fun recognize(image: FormulaPixels): String {
        val prepared = FormulaPixels.prepare(image) { candidate ->
            imageTensor(candidate).use { tensor ->
                sessions[0].run(mapOf("input" to tensor)).use { result ->
                    argmax((result[0] as OnnxTensor).floatBuffer)
                }
            }
        }
        imageTensor(prepared).use { tensor ->
            sessions[1].run(mapOf("input" to tensor)).use { encoded ->
                val context = encoded[0] as OnnxTensor
                val ids = mutableListOf(1L)
                repeat(256) {
                    if (Thread.currentThread().isInterrupted) throw InterruptedException()
                    val n = ids.size
                    val maskBytes = ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder())
                    repeat(n) { maskBytes.put(1.toByte()) }
                    maskBytes.flip()
                    OnnxTensor.createTensor(env, LongBuffer.wrap(ids.toLongArray()), longArrayOf(1, n.toLong())).use { tokens ->
                        OnnxTensor.createTensor(env, maskBytes, longArrayOf(1, n.toLong()), OnnxJavaType.BOOL).use { mask ->
                            sessions[2].run(mapOf("x" to tokens, "mask" to mask, "context" to context)).use { output ->
                                val next = argmax((output[0] as OnnxTensor).floatBuffer)
                                if (next == 2) {
                                    val latex = ids.drop(1).joinToString("") { id ->
                                        vocabulary.getOrNull(id.toInt()).orEmpty()
                                    }.replace("Ġ", " ").replace("Ċ", " ").trim()
                                    require(latex.isNotBlank()) { "No equation was recognized." }
                                    return latex
                                }
                                require(next >= 3 && next < vocabulary.size) { "The model produced an invalid token. Try a tighter crop." }
                                ids.add(next.toLong())
                            }
                        }
                    }
                }
                throw IllegalArgumentException("Equation is too long. Try cropping it into smaller parts.")
            }
        }
    }

    override fun close() { sessions.forEach { it.close() } }
}
