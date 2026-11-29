package pianoanchor.platform.androidnetwork

import pianoanchor.core.model.Release
import pianoanchor.core.ports.UpdateCheckPort
import pianoanchor.testing.UpdateCheckPortContractTest

class GitHubUpdateCheckAdapterContractTest : UpdateCheckPortContractTest() {
    override fun createPublishing(release: Release): UpdateCheckPort =
        adapter(
            FakeHttpClient(
                HttpResponse(200, """{"tag_name":"v${release.version}","html_url":"${release.pageUrl}"}"""),
            ),
        )

    override fun createFailing(): List<UpdateCheckPort> =
        listOf(
            FakeHttpClient(failure = RuntimeException("offline")),
            FakeHttpClient(HttpResponse(404, "{}")),
            FakeHttpClient(HttpResponse(200, "<html>")),
        ).map(::adapter)

    private fun adapter(getter: HttpClient) = GitHubUpdateCheckAdapter(getter, "0.1.0", REPOSITORY)
}

internal const val REPOSITORY = "kaushikvapiwala/Piano-Anchor"
