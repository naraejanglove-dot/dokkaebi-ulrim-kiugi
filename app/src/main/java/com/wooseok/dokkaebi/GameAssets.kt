package com.wooseok.dokkaebi

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

// AI 생성 에셋(WebP)을 base64 텍스트 파일로 app/src/main/assets/ 에 담았다.
// GitHub 커넥터가 바이너리 푸시를 지원하지 않아 프로토타입 단계에서 이 방식을 쓴다.
// Kotlin 소스에 문자열로 넣으면 컴파일러 힙이 터져서(2026-12-17 빌드 #3·#4 실패) 파일로 뺐다.
// 정식 단계에서는 res/drawable 또는 에셋 번들로 옮길 것.
object GameAssets {
    fun loadBitmap(context: Context, name: String): ImageBitmap {
        val base64 = context.assets.open(name).bufferedReader().use { it.readText() }
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size).asImageBitmap()
    }
}
