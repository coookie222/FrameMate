package com.framemate.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import okhttp3.OkHttpClient

/**
 * 앱 전체에서 쓰는 이미지 로더를 만든다.
 * Wikimedia 같은 공유 사진 서버는 앱을 알아볼 수 없는 요청(OkHttp 기본 User-Agent)을 403으로 막아서,
 * 모든 이미지 요청에 FrameMate User-Agent를 붙인다.
 */
class FrameMateApplication : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient {
                OkHttpClient.Builder()
                    .addInterceptor { chain ->
                        chain.proceed(
                            chain.request().newBuilder()
                                .header("User-Agent", FRAMEMATE_USER_AGENT)
                                .build(),
                        )
                    }
                    .build()
            }
            .build()
}

/** Wikimedia 등 외부 사진 서버 정책에 맞춰 앱 이름과 연락처(저장소 주소)를 밝힌다. */
const val FRAMEMATE_USER_AGENT = "FrameMate-Android (https://github.com/coookie222/FrameMate)"
