package com.example.data.remote

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

object NetworkClient {

    private val userAgentInterceptor = Interceptor { chain ->
        val req = chain.request().newBuilder()
            .header("User-Agent", "TegasMapAndroid/1.0 (https://tegasmap.app)")
            .header("Accept", "application/json")
            .build()
        chain.proceed(req)
    }

    val okHttpClient: OkHttpClient by lazy {
        val logger = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .addInterceptor(userAgentInterceptor)
            .addInterceptor(logger)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private fun buildRetrofit(baseUrl: String): Retrofit = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()

    val nominatimApi: NominatimApi by lazy {
        buildRetrofit("https://nominatim.openstreetmap.org/").create(NominatimApi::class.java)
    }

    val osrmApi: OsrmApi by lazy {
        buildRetrofit("https://router.project-osrm.org/").create(OsrmApi::class.java)
    }

    val openMeteoApi: OpenMeteoApi by lazy {
        buildRetrofit("https://api.open-meteo.com/").create(OpenMeteoApi::class.java)
    }

    val overpassApi: OverpassApi by lazy {
        buildRetrofit("https://overpass-api.de/").create(OverpassApi::class.java)
    }

    val rainViewerApi: RainViewerApi by lazy {
        buildRetrofit("https://api.rainviewer.com/").create(RainViewerApi::class.java)
    }
}
