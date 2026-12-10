package com.github.tukcps.sysmd.model.generator

import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.time.Duration

/**
 * Downloads official OMG resources (KerML, SysML, ...).
 *
 * This tool is intended to be executed manually whenever the
 * metamodel should be updated to a newer OMG release.
 */
object OMGDownloader {
    val KERML_FILE =
        Path.of("src/main/resources/metamodel/KerML.xmi")

    val SYSML_FILE =
        Path.of("src/main/resources/metamodel/SysML.xmi")

    /** Timeout for establishing a connection to the OMG servers. */
    private val CONNECT_TIMEOUT: Duration = Duration.ofSeconds(30)

    /** Timeout for a complete resource download. */
    private val REQUEST_TIMEOUT: Duration = Duration.ofMinutes(5)

    /**
     * Client shared by all downloads, so that the requests to the OMG servers
     * reuse a single connection. Created on demand, as the common case is that
     * every resource is already present locally.
     */
    private val client: HttpClient by lazy {
        HttpClient.newBuilder()
            // The spec URLs redirect, in part from http to https.
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(CONNECT_TIMEOUT)
            .build()
    }

    /** Shorthand for default GET configuration */
    private inline fun get(url : String, conf : HttpRequest.Builder.() -> Unit = {}) : HttpRequest = HttpRequest
        .newBuilder(URI.create(url))
        // The OMG servers reject the default curl and Java user agents.
        .header("User-Agent", GeneratorConfiguration.USER_AGENT)
        .timeout(REQUEST_TIMEOUT)
        .GET()
        .apply { conf() }
        .build()

    fun updateKerML() = ensureDownloaded(GeneratorConfiguration.KERML_SOURCE, KERML_FILE)
    fun updateSysML() = ensureDownloaded(GeneratorConfiguration.SYSML_SOURCE, SYSML_FILE)

    fun updateAll() {
        updateKerML()
        updateSysML()
    }

    fun ensureDownloaded(url: String, target: Path) {
        if (Files.exists(target))
            return

        download(url, target)
    }

    fun download(url: String, target: Path) {

        Files.createDirectories(target.parent)

        println("Downloading")
        println("  $url")
        println("→ $target")

        val response = client.send(
            get(url),
            HttpResponse.BodyHandlers.ofFile(
                target,
                StandardOpenOption.CREATE,
                StandardOpenOption.WRITE,
                StandardOpenOption.TRUNCATE_EXISTING
            )
        )

        if (response.statusCode() != 200) {
            // ofFile writes to the file regardless of status
            Files.deleteIfExists(target)

            // httpClient (and http/2) has no reason phrase
            throw IOException("Download of ${response.uri()} failed with HTTP status ${response.statusCode()}.")
        }

        println("Done.")
    }
}
