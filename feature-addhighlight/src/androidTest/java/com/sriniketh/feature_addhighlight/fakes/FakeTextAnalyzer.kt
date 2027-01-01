package com.sriniketh.feature_addhighlight.fakes

import android.net.Uri
import com.google.mlkit.vision.text.Text
import com.sriniketh.feature_addhighlight.TextAnalyzer

class FakeTextAnalyzer : TextAnalyzer {

    var shouldThrowException = false
    var textToReturn = "Fake analyzed text from image"

    override suspend fun analyzeImage(uri: Uri): Text {
        if (shouldThrowException) {
            throw RuntimeException("Text analysis failed")
        }
        return Text(textToReturn, emptyList<Text.TextBlock>())
    }
}
