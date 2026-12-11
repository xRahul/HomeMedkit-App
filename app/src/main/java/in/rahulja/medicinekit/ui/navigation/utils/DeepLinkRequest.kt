package `in`.rahulja.medicinekit.ui.navigation.utils

import android.net.Uri

internal class DeepLinkRequest(val uri: Uri) {
    val pathSegments: List<String> = uri.pathSegments
    val queries = buildMap {
        uri.queryParameterNames.forEach { argName ->
            uri.getQueryParameter(argName)?.let { put(argName, it) }
        }
    }
}