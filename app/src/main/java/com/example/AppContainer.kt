package com.example

import android.content.Context
import com.example.data.AiDirectorEngine
import com.example.data.AmbientLightManager
import com.example.data.DigitalTwinManager
import com.example.data.DirectMediaUploader
import com.example.data.E2eeMediaResolver
import com.example.data.FluidPhysicsManager
import com.example.data.GhostModeShieldManager
import com.example.data.GroupCanvasSyncEngine
import com.example.data.GyroscopeTiltManager
import com.example.data.HapticPulseManager
import com.example.data.MediaProcessor
import com.example.data.MonogramNotificationManager
import com.example.data.MonogramRepository
import com.example.data.OfflineMeshManager
import com.example.data.OnDeviceDepthEstimator
import com.example.data.SessionStore
import com.example.data.ShakeSerendipityManager
import com.example.data.SteganographyManager
import com.example.data.SupabaseApi
import com.example.data.SupabaseConfig
import com.example.data.SupabaseRealtimeClient
import com.example.data.SwarmAudioManager
import com.example.data.UltrasonicBeamManager
import com.example.data.VoiceSpeechTranslationEngine
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val sessionStore = SessionStore(appContext)
    val ghostModeShieldManager = GhostModeShieldManager(sessionStore)
    val notificationManager = MonogramNotificationManager(appContext, sessionStore)
    val steganographyManager = SteganographyManager(appContext)
    val mediaProcessor = MediaProcessor(appContext, ghostModeShieldManager, steganographyManager)
    val aiDirectorEngine = AiDirectorEngine(appContext, mediaProcessor)
    val mediaUploader = DirectMediaUploader()
    val e2eeMediaResolver = E2eeMediaResolver(appContext)
    val voiceSpeechEngine = VoiceSpeechTranslationEngine(appContext)
    val groupCanvasSyncEngine = GroupCanvasSyncEngine(appContext)
    val offlineMeshManager = OfflineMeshManager(appContext, voiceSpeechEngine)
    val gyroTiltManager = GyroscopeTiltManager(appContext)
    val depthEstimator = OnDeviceDepthEstimator(appContext)
    val ultrasonicBeamManager = UltrasonicBeamManager(appContext)
    val digitalTwinManager = DigitalTwinManager(appContext)
    val swarmAudioManager = SwarmAudioManager(appContext)
    val hapticPulseManager = HapticPulseManager(appContext)
    val fluidPhysicsManager = FluidPhysicsManager(appContext)
    val ambientLightManager = AmbientLightManager(appContext, sessionStore)
    val shakeSerendipityManager = ShakeSerendipityManager(
        context = appContext,
        sessionStore = sessionStore,
        fluidPhysicsManager = fluidPhysicsManager,
        hapticPulseManager = hapticPulseManager,
    )

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val supabaseOkHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val key = SupabaseConfig.anonKey
            val builder = chain.request().newBuilder()
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
            if (key.isNotBlank()) {
                builder.header("apikey", key)
                builder.header("Authorization", "Bearer $key")
            }
            chain.proceed(builder.build())
        }
        .build()

    private val realtimeOkHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    private val supabaseApi: SupabaseApi = Retrofit.Builder()
        .baseUrl(SupabaseConfig.baseRestUrl)
        .client(supabaseOkHttp)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(SupabaseApi::class.java)

    val realtimeClient = SupabaseRealtimeClient(realtimeOkHttp)

    val repository = MonogramRepository(
        api = supabaseApi,
        sessionStore = sessionStore,
        mediaProcessor = mediaProcessor,
        mediaUploader = mediaUploader,
        notificationManager = notificationManager,
        e2eeMediaResolver = e2eeMediaResolver,
    )

    val aiStudioRepository = com.example.data.AiStudioRepository(
        context = appContext,
        sessionStore = sessionStore,
        moshi = moshi,
    )
}
