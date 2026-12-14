package com.tkofficial.youfaa.core.network

import com.tkofficial.youfaa.core.model.ApiProviderType
import com.tkofficial.youfaa.core.model.ApiResult
import com.tkofficial.youfaa.core.model.AppError
import com.tkofficial.youfaa.core.model.ProviderCapabilities
import com.tkofficial.youfaa.core.model.ProviderInstance
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl

class InstanceDiscoveryRepository(
    private val httpClient: YouFaaHttpClient,
) {
    companion object {
        const val INITIAL_PIPED_URL = "https://api.piped.private.coffee"
        const val INITIAL_INVIDIOUS_URL = "https://invidious.f5.si"
        const val PIPED_INSTANCES_DOC_URL =
            "https://raw.githubusercontent.com/TeamPiped/documentation/main/content/docs/public-instances/index.md"
        const val INVIDIOUS_INSTANCES_JSON_URL = "https://api.invidious.io/instances.json"
    }

    fun initialCandidates(): List<ProviderInstance> = listOf(
        ProviderInstance(
            name = "Private Coffee (Piped)",
            baseUrl = INITIAL_PIPED_URL,
            provider = ApiProviderType.PIPED,
            isDefaultCandidate = true,
        ),
        ProviderInstance(
            name = "Invidious F5.si",
            baseUrl = INITIAL_INVIDIOUS_URL,
            provider = ApiProviderType.INVIDIOUS,
            isDefaultCandidate = true,
        ),
    )

    suspend fun fetchPipedInstances(): ApiResult<List<ProviderInstance>> {
        val rawResult = httpClient.getString(
            url = PIPED_INSTANCES_DOC_URL.toHttpUrl(),
            provider = ApiProviderType.PIPED,
            endpointLabel = "piped_public_instances",
        )
        return when (rawResult) {
            is ApiResult.Failure -> rawResult
            is ApiResult.Success -> {
                val parsed = parsePipedMarkdown(rawResult.data)
                if (parsed.isEmpty()) {
                    ApiResult.Failure(AppError.InvalidResponse("Could not parse Piped instance list"))
                } else {
                    ApiResult.Success(parsed, ApiProviderType.PIPED)
                }
            }
        }
    }

    suspend fun fetchInvidiousInstances(): ApiResult<List<ProviderInstance>> {
        val rawResult = httpClient.getString(
            url = INVIDIOUS_INSTANCES_JSON_URL.toHttpUrl(),
            provider = ApiProviderType.INVIDIOUS,
            endpointLabel = "invidious_public_instances",
        )
        return when (rawResult) {
            is ApiResult.Failure -> rawResult
            is ApiResult.Success -> {
                val parsed = parseInvidiousInstancesJson(rawResult.data)
                if (parsed.isEmpty()) {
                    ApiResult.Failure(AppError.InvalidResponse("Could not parse Invidious instances JSON"))
                } else {
                    ApiResult.Success(parsed, ApiProviderType.INVIDIOUS)
                }
            }
        }
    }

    internal fun parsePipedMarkdown(markdown: String): List<ProviderInstance> {
        val results = mutableListOf<ProviderInstance>()
        val urlRegex = Regex("https://[A-Za-z0-9._~:/?#\\[\\]@!$&'()*+,;=%-]+")

        markdown.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.contains("|")) {
                val cells = trimmed.split('|').map { it.trim() }.filter { it.isNotEmpty() }
                val firstCell = cells.firstOrNull().orEmpty()
                if (cells.size >= 2 &&
                    !firstCell.startsWith("---") &&
                    !firstCell.startsWith(":--") &&
                    !firstCell.equals("Name", ignoreCase = true) &&
                    !firstCell.equals("Instance", ignoreCase = true)
                ) {
                    val nameCell = firstCell.replace(Regex("\\[([^]]+)]\\([^)]+\\)"), "$1").trim()
                    val apiCandidate = cells.drop(1).firstNotNullOfOrNull { cell ->
                        urlRegex.find(cell)?.value?.let(UrlValidator::normalizeHttpsBaseUrl)
                    }
                    if (apiCandidate != null && isValidPipedApiCandidate(apiCandidate)) {
                        val region = cells.getOrNull(2)?.takeIf { it.length in 2..20 && !it.startsWith("http") }
                        results.add(
                            ProviderInstance(
                                name = nameCell.ifBlank { apiCandidate.removePrefix("https://") },
                                baseUrl = apiCandidate,
                                provider = ApiProviderType.PIPED,
                                region = region,
                            ),
                        )
                    }
                }
            }
        }

        return results.distinctBy { it.baseUrl }
    }

    internal fun parseInvidiousInstancesJson(rawJson: String): List<ProviderInstance> {
        return try {
            val root = httpClient.json.parseToJsonElement(rawJson) as? JsonArray ?: return emptyList()
            val parsed = mutableListOf<ProviderInstance>()

            root.forEach { entry ->
                val tuple = entry as? JsonArray ?: return@forEach
                if (tuple.size < 2) return@forEach
                val domain = (tuple[0] as? JsonPrimitive)?.contentOrNull ?: return@forEach
                val meta = tuple[1] as? JsonObject ?: return@forEach

                val type = (meta["type"] as? JsonPrimitive)?.contentOrNull?.lowercase()
                val apiEnabled = (meta["api"] as? JsonPrimitive)?.booleanOrNull
                val uri = (meta["uri"] as? JsonPrimitive)?.contentOrNull
                val region = (meta["region"] as? JsonPrimitive)?.contentOrNull

                if (type != null && type != "https") return@forEach
                if (apiEnabled == false) return@forEach

                val candidateUrl = UrlValidator.normalizeHttpsBaseUrl(uri ?: "https://$domain")
                    ?: return@forEach

                val monitorObj = meta["monitor"] as? JsonObject
                val monitorStatus = (monitorObj?.get("statusClass") as? JsonPrimitive)?.contentOrNull
                val initialStatus = when (monitorStatus?.lowercase()) {
                    "success" -> com.tkofficial.youfaa.core.model.InstanceHealthStatus.HEALTHY
                    "warning" -> com.tkofficial.youfaa.core.model.InstanceHealthStatus.DEGRADED
                    "danger" -> com.tkofficial.youfaa.core.model.InstanceHealthStatus.UNREACHABLE
                    else -> com.tkofficial.youfaa.core.model.InstanceHealthStatus.UNKNOWN
                }

                parsed.add(
                    ProviderInstance(
                        name = domain,
                        baseUrl = candidateUrl,
                        provider = ApiProviderType.INVIDIOUS,
                        region = region,
                        healthStatus = initialStatus,
                        capabilities = ProviderCapabilities(
                            supportsTrending = true,
                            supportsPopular = true,
                            supportsShorts = true,
                            supportsCaptionsEndpoint = true,
                            supportsChannelTabs = true,
                            supportsMixes = true,
                            supportsHashtags = true,
                            supportsResolveUrl = true,
                        ),
                    ),
                )
            }
            parsed.distinctBy { it.baseUrl }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun isValidPipedApiCandidate(url: String): Boolean {
        val lower = url.lowercase()
        return !lower.contains("github.com") &&
            !lower.contains("matrix.to") &&
            !lower.contains("uptime") &&
            !lower.contains("shields.io") &&
            !lower.contains("donate") &&
            !lower.endsWith("piped.video")
    }
}
