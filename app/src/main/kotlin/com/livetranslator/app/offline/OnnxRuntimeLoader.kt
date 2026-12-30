package com.livetranslator.app.offline

import ai.onnxruntime.OrtEnvironment

object OnnxRuntimeLoader {
    fun environment(): OrtEnvironment = OrtEnvironment.getEnvironment()
}
