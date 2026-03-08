package com.upscaler.video4k.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.gpu.CompatibilityList
import org.tensorflow.lite.gpu.GpuDelegate
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Real-ESRGAN based upscaling engine using TensorFlow Lite.
 *
 * This engine loads a Real-ESRGAN model (converted to TFLite format) and runs
 * inference on-device using GPU delegation for maximum performance.
 *
 * The model processes image tiles and reassembles them for memory efficiency,
 * allowing upscaling of high-resolution frames without running out of memory.
 */
@Singleton
class RealESRGANEngine @Inject constructor(
    @ApplicationContext private val context: Context
) : UpscalerEngine {

    private var interpreter: Interpreter? = null
    private var gpuDelegate: GpuDelegate? = null
    private var isInitialized = false
    private var gpuEnabled = false
    private var currentScaleFactor = 4

    // Tile processing for memory efficiency
    private val tileSize = 128
    private val tilePadding = 8

    companion object {
        private const val TAG = "RealESRGANEngine"
        private const val MODEL_FILE = "realesrgan_x4.tflite"
        private const val PIXEL_SIZE = 3 // RGB channels
        private const val FLOAT_BYTES = 4
    }

    override suspend fun initialize(useGpu: Boolean, scaleFactor: Int, numThreads: Int) {
        withContext(Dispatchers.IO) {
            try {
                release()
                currentScaleFactor = scaleFactor

                val options = Interpreter.Options().apply {
                    setNumThreads(numThreads)
                    setUseXNNPACK(true)
                }

                // Try GPU acceleration first
                if (useGpu) {
                    val compatList = CompatibilityList()
                    if (compatList.isDelegateSupportedOnThisDevice) {
                        val delegateOptions = compatList.bestOptionsForThisDevice
                        gpuDelegate = GpuDelegate(delegateOptions)
                        options.addDelegate(gpuDelegate)
                        gpuEnabled = true
                        Log.i(TAG, "GPU delegate enabled successfully")
                    } else {
                        Log.w(TAG, "GPU delegate not supported, falling back to CPU with XNNPACK")
                        gpuEnabled = false
                    }
                }

                val modelBuffer = loadModelFile()
                interpreter = Interpreter(modelBuffer, options)

                // Warm up the model with a small test input
                warmUp()

                isInitialized = true
                Log.i(TAG, "Engine initialized: GPU=$gpuEnabled, Scale=${scaleFactor}x")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize with GPU, retrying CPU-only", e)
                // Fallback to CPU if GPU fails
                gpuDelegate?.close()
                gpuDelegate = null
                gpuEnabled = false

                val cpuOptions = Interpreter.Options().apply {
                    setNumThreads(numThreads)
                    setUseXNNPACK(true)
                }

                val modelBuffer = loadModelFile()
                interpreter = Interpreter(modelBuffer, cpuOptions)
                warmUp()
                isInitialized = true
                Log.i(TAG, "Engine initialized (CPU fallback): Scale=${scaleFactor}x")
            }
        }
    }

    override suspend fun upscaleFrame(input: Bitmap): Bitmap {
        check(isInitialized) { "Engine not initialized. Call initialize() first." }

        return withContext(Dispatchers.Default) {
            upscaleWithTiling(input)
        }
    }

    override suspend fun upscaleBatch(inputs: List<Bitmap>): List<Bitmap> {
        check(isInitialized) { "Engine not initialized. Call initialize() first." }

        return withContext(Dispatchers.Default) {
            inputs.map { upscaleWithTiling(it) }
        }
    }

    /**
     * Tile-based upscaling for memory efficiency.
     * Splits the input image into overlapping tiles, upscales each tile,
     * and blends them back together to avoid seam artifacts.
     */
    private fun upscaleWithTiling(input: Bitmap): Bitmap {
        val inputWidth = input.width
        val inputHeight = input.height
        val outputWidth = inputWidth * currentScaleFactor
        val outputHeight = inputHeight * currentScaleFactor

        // For small images, process directly without tiling
        if (inputWidth <= tileSize && inputHeight <= tileSize) {
            return upscaleTile(input)
        }

        val output = Bitmap.createBitmap(outputWidth, outputHeight, Bitmap.Config.ARGB_8888)

        val effectiveTileSize = tileSize - 2 * tilePadding
        val tilesX = (inputWidth + effectiveTileSize - 1) / effectiveTileSize
        val tilesY = (inputHeight + effectiveTileSize - 1) / effectiveTileSize

        for (ty in 0 until tilesY) {
            for (tx in 0 until tilesX) {
                val startX = (tx * effectiveTileSize - tilePadding).coerceIn(0, inputWidth - 1)
                val startY = (ty * effectiveTileSize - tilePadding).coerceIn(0, inputHeight - 1)
                val endX = (startX + tileSize).coerceAtMost(inputWidth)
                val endY = (startY + tileSize).coerceAtMost(inputHeight)

                val tileWidth = endX - startX
                val tileHeight = endY - startY

                // Extract tile from input
                val tile = Bitmap.createBitmap(input, startX, startY, tileWidth, tileHeight)

                // Pad tile to tileSize x tileSize if needed
                val paddedTile = if (tileWidth < tileSize || tileHeight < tileSize) {
                    val padded = Bitmap.createBitmap(tileSize, tileSize, Bitmap.Config.ARGB_8888)
                    val canvas = android.graphics.Canvas(padded)
                    canvas.drawBitmap(tile, 0f, 0f, null)
                    tile.recycle()
                    padded
                } else {
                    tile
                }

                // Upscale the tile
                val upscaledTile = upscaleTile(paddedTile)
                paddedTile.recycle()

                // Calculate the output region (excluding padding)
                val outStartX = tx * effectiveTileSize * currentScaleFactor
                val outStartY = ty * effectiveTileSize * currentScaleFactor

                val padLeft = if (startX == tx * effectiveTileSize - tilePadding && tx > 0) {
                    tilePadding * currentScaleFactor
                } else 0
                val padTop = if (startY == ty * effectiveTileSize - tilePadding && ty > 0) {
                    tilePadding * currentScaleFactor
                } else 0

                val copyWidth = (tileWidth * currentScaleFactor - padLeft)
                    .coerceAtMost(outputWidth - outStartX)
                val copyHeight = (tileHeight * currentScaleFactor - padTop)
                    .coerceAtMost(outputHeight - outStartY)

                if (copyWidth > 0 && copyHeight > 0) {
                    val region = Bitmap.createBitmap(
                        upscaledTile, padLeft, padTop,
                        copyWidth.coerceAtMost(upscaledTile.width - padLeft),
                        copyHeight.coerceAtMost(upscaledTile.height - padTop)
                    )
                    val canvas = android.graphics.Canvas(output)
                    canvas.drawBitmap(region, outStartX.toFloat(), outStartY.toFloat(), null)
                    region.recycle()
                }

                upscaledTile.recycle()
            }
        }

        return output
    }

    /**
     * Upscale a single tile using the TFLite model.
     */
    private fun upscaleTile(tile: Bitmap): Bitmap {
        val interp = interpreter ?: throw IllegalStateException("Interpreter not available")

        val inputWidth = tile.width
        val inputHeight = tile.height
        val outputWidth = inputWidth * currentScaleFactor
        val outputHeight = inputHeight * currentScaleFactor

        // Prepare input buffer: [1, height, width, 3] float32
        val inputBuffer = ByteBuffer.allocateDirect(
            1 * inputHeight * inputWidth * PIXEL_SIZE * FLOAT_BYTES
        ).apply {
            order(ByteOrder.nativeOrder())
        }

        // Normalize pixel values to [0, 1]
        val pixels = IntArray(inputWidth * inputHeight)
        tile.getPixels(pixels, 0, inputWidth, 0, 0, inputWidth, inputHeight)

        inputBuffer.rewind()
        for (pixel in pixels) {
            inputBuffer.putFloat(Color.red(pixel) / 255.0f)
            inputBuffer.putFloat(Color.green(pixel) / 255.0f)
            inputBuffer.putFloat(Color.blue(pixel) / 255.0f)
        }

        // Prepare output buffer: [1, outputHeight, outputWidth, 3] float32
        val outputBuffer = ByteBuffer.allocateDirect(
            1 * outputHeight * outputWidth * PIXEL_SIZE * FLOAT_BYTES
        ).apply {
            order(ByteOrder.nativeOrder())
        }

        // Resize input/output tensors dynamically
        interp.resizeInput(0, intArrayOf(1, inputHeight, inputWidth, PIXEL_SIZE))
        interp.allocateTensors()

        // Run inference
        inputBuffer.rewind()
        outputBuffer.rewind()
        interp.run(inputBuffer, outputBuffer)

        // Convert output buffer to bitmap
        val outputBitmap = Bitmap.createBitmap(outputWidth, outputHeight, Bitmap.Config.ARGB_8888)
        val outputPixels = IntArray(outputWidth * outputHeight)

        outputBuffer.rewind()
        for (i in outputPixels.indices) {
            val r = (outputBuffer.float * 255.0f).toInt().coerceIn(0, 255)
            val g = (outputBuffer.float * 255.0f).toInt().coerceIn(0, 255)
            val b = (outputBuffer.float * 255.0f).toInt().coerceIn(0, 255)
            outputPixels[i] = Color.rgb(r, g, b)
        }

        outputBitmap.setPixels(outputPixels, 0, outputWidth, 0, 0, outputWidth, outputHeight)
        return outputBitmap
    }

    private fun warmUp() {
        val warmUpSize = 16
        val inputBuffer = ByteBuffer.allocateDirect(
            1 * warmUpSize * warmUpSize * PIXEL_SIZE * FLOAT_BYTES
        ).apply {
            order(ByteOrder.nativeOrder())
            rewind()
            // Fill with zeros
            repeat(warmUpSize * warmUpSize * PIXEL_SIZE) { putFloat(0f) }
        }

        val outputSize = warmUpSize * currentScaleFactor
        val outputBuffer = ByteBuffer.allocateDirect(
            1 * outputSize * outputSize * PIXEL_SIZE * FLOAT_BYTES
        ).apply {
            order(ByteOrder.nativeOrder())
        }

        interpreter?.let { interp ->
            interp.resizeInput(0, intArrayOf(1, warmUpSize, warmUpSize, PIXEL_SIZE))
            interp.allocateTensors()
            inputBuffer.rewind()
            outputBuffer.rewind()
            interp.run(inputBuffer, outputBuffer)
        }

        Log.d(TAG, "Model warm-up completed")
    }

    private fun loadModelFile(): MappedByteBuffer {
        val assetFileDescriptor = context.assets.openFd(MODEL_FILE)
        val inputStream = FileInputStream(assetFileDescriptor.fileDescriptor)
        val fileChannel = inputStream.channel
        val startOffset = assetFileDescriptor.startOffset
        val declaredLength = assetFileDescriptor.declaredLength
        return fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength)
    }

    override fun isReady(): Boolean = isInitialized

    override fun isGpuEnabled(): Boolean = gpuEnabled

    override fun getScaleFactor(): Int = currentScaleFactor

    override fun release() {
        interpreter?.close()
        interpreter = null
        gpuDelegate?.close()
        gpuDelegate = null
        isInitialized = false
        gpuEnabled = false
        Log.d(TAG, "Engine resources released")
    }
}
