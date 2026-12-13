package com.tkofficial.youfaa

import android.app.Application
import com.tkofficial.youfaa.core.database.LocalLibraryRepository
import com.tkofficial.youfaa.core.database.YouFaaDatabase
import com.tkofficial.youfaa.core.network.AndroidNetworkStatusMonitor
import com.tkofficial.youfaa.core.network.ApiInstanceRepository
import com.tkofficial.youfaa.core.network.InstanceDiscoveryRepository
import com.tkofficial.youfaa.core.network.InstanceHealthChecker
import com.tkofficial.youfaa.core.network.NetworkStatusMonitor
import com.tkofficial.youfaa.core.network.PaginationCoordinator
import com.tkofficial.youfaa.core.network.ProviderRouter
import com.tkofficial.youfaa.core.network.RateLimitHandler
import com.tkofficial.youfaa.core.network.RequestCache
import com.tkofficial.youfaa.core.network.UnifiedVideoRepository
import com.tkofficial.youfaa.core.network.YouFaaHttpClient
import com.tkofficial.youfaa.core.network.service.InvidiousApiService
import com.tkofficial.youfaa.core.network.service.PipedApiService
import com.tkofficial.youfaa.core.preferences.DataStoreUserPreferencesRepository
import com.tkofficial.youfaa.core.preferences.UserPreferencesRepository
import com.tkofficial.youfaa.core.download.AndroidMediaOutputPublisher
import com.tkofficial.youfaa.core.download.DownloadRepository
import com.tkofficial.youfaa.core.preferences.userPreferencesDataStore
import java.io.File

class AppContainer(application: Application) {
    val networkStatusMonitor: NetworkStatusMonitor = AndroidNetworkStatusMonitor(application)
    val preferencesRepository: UserPreferencesRepository =
        DataStoreUserPreferencesRepository(application.userPreferencesDataStore)

    val httpClient = YouFaaHttpClient()
    val pipedApiService = PipedApiService(httpClient)
    val invidiousApiService = InvidiousApiService(httpClient)
    val discoveryRepository = InstanceDiscoveryRepository(httpClient)
    val healthChecker = InstanceHealthChecker(pipedApiService, invidiousApiService)
    val instanceRepository = ApiInstanceRepository(
        discoveryRepository = discoveryRepository,
        healthChecker = healthChecker,
        networkStatusMonitor = networkStatusMonitor,
    )
    val rateLimitHandler = RateLimitHandler()
    val requestCache = RequestCache()
    val providerRouter = ProviderRouter(
        instanceRepository = instanceRepository,
        rateLimitHandler = rateLimitHandler,
        networkStatusMonitor = networkStatusMonitor,
    )
    val videoRepository = UnifiedVideoRepository(
        pipedService = pipedApiService,
        invidiousService = invidiousApiService,
        router = providerRouter,
        cache = requestCache,
    )
    val paginationCoordinator = PaginationCoordinator()

    private val database: YouFaaDatabase by lazy { YouFaaDatabase.build(application) }
    val localLibraryRepository: LocalLibraryRepository by lazy {
        LocalLibraryRepository(
            historyDao = database.watchHistoryDao(),
            progressDao = database.watchProgressDao(),
            watchLaterDao = database.watchLaterDao(),
            playlistDao = database.localPlaylistDao(),
            subscriptionDao = database.localSubscriptionDao(),
            searchHistoryDao = database.searchHistoryDao(),
        )
    }
    val downloadRepository: DownloadRepository by lazy {
        DownloadRepository(
            downloadDao = database.downloadDao(),
            stagingDir = File(application.filesDir, "download_staging"),
            publisher = AndroidMediaOutputPublisher(application),
        )
    }
}

class YouFaaApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
