/* SPDX-License-Identifier: GPL-3.0-only */
package app.myspoti.ytmusic

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** The playlist edit response, adapted from Sonar's InnerTube response model. */
internal fun playlistEditAdded(answer: JsonObject, videoId: String): Boolean {
    val status = (answer["status"] as? JsonPrimitive)?.contentOrNull
    val edits = answer["playlistEditResults"] as? JsonArray
    return status == "STATUS_SUCCEEDED" && YtmParse.deep(edits, "playlistEditVideoAddedResultData")
        .any { (it["videoId"] as? JsonPrimitive)?.contentOrNull == videoId }
}
