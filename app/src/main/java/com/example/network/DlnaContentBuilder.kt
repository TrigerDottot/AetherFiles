package com.example.network

import com.example.data.db.IndexedFileEntity
import com.example.data.prefs.FolderScopeResolver
import com.example.data.prefs.ProtocolScopeMode
import com.example.data.prefs.WorkspacePreferences

internal data class DlnaContainerNode(
    val id: String,
    val parentId: String,
    val title: String,
    val childItems: List<IndexedFileEntity>
)

internal data class DlnaCatalogSnapshot(
    val serverName: String,
    val allItems: List<IndexedFileEntity>,
    val rootContainers: List<DlnaContainerNode>,
    val containersById: Map<String, DlnaContainerNode>,
    val itemIndexByUri: Map<String, Int>
)

/**
 * Pure UPnP ContentDirectory:1 hierarchy builder & DIDL-Lite XML formatter.
 *
 * Filters media files according to independent DLNA folder scope + media-type switches
 * and generates deterministic `container:<hash>` ObjectIDs for Smart TV bookmarks.
 */
internal object DlnaContentBuilder {

    const val CONTAINER_VIDEO = "container:video"
    const val CONTAINER_AUDIO = "container:audio"
    const val CONTAINER_IMAGES = "container:images"

    fun buildCatalogSnapshot(
        allVisibleFiles: List<IndexedFileEntity>,
        prefs: WorkspacePreferences,
        customFolderMembers: Map<Long, Set<String>>,
        fileExistsCheck: (IndexedFileEntity) -> Boolean
    ): DlnaCatalogSnapshot {
        val matcher = FolderScopeResolver.compileMatcher(
            mode = prefs.dlnaScopeMode,
            targets = prefs.dlnaSelectedFolders,
            customFolderMemberUris = customFolderMembers,
            excludeEncrypted = true
        )
        val filteredItems = ArrayList<IndexedFileEntity>(allVisibleFiles.size)
        val itemIndexByUri = HashMap<String, Int>(allVisibleFiles.size)

        val rootContainers: List<DlnaContainerNode>
        if (prefs.dlnaScopeMode == ProtocolScopeMode.ALL) {
            val videos = if (prefs.dlnaAllowVideo) ArrayList<IndexedFileEntity>() else null
            val audio = if (prefs.dlnaAllowAudio) ArrayList<IndexedFileEntity>() else null
            val images = if (prefs.dlnaAllowImages) ArrayList<IndexedFileEntity>() else null

            for (i in allVisibleFiles.indices) {
                val item = allVisibleFiles[i]
                if (!matcher.isEligible(item)) continue
                val mime = item.mimeType
                val bucket = when {
                    mime.startsWith("video/") -> videos
                    mime.startsWith("audio/") -> audio
                    mime.startsWith("image/") -> images
                    else -> null
                } ?: continue
                if (!fileExistsCheck(item)) continue
                itemIndexByUri[item.uriString] = filteredItems.size
                filteredItems.add(item)
                bucket.add(item)
            }

            rootContainers = buildList(3) {
                if (!videos.isNullOrEmpty()) add(DlnaContainerNode(CONTAINER_VIDEO, "0", "Videos", videos))
                if (!audio.isNullOrEmpty()) add(DlnaContainerNode(CONTAINER_AUDIO, "0", "Audio", audio))
                if (!images.isNullOrEmpty()) add(DlnaContainerNode(CONTAINER_IMAGES, "0", "Photos", images))
            }
        } else {
            val targetMatchers = matcher.targetMatchers
            val buckets = Array(targetMatchers.size) { ArrayList<IndexedFileEntity>() }

            for (i in allVisibleFiles.indices) {
                val item = allVisibleFiles[i]
                if (!matcher.isEligible(item)) continue
                val mime = item.mimeType
                val allowedByType = when {
                    mime.startsWith("video/") -> prefs.dlnaAllowVideo
                    mime.startsWith("audio/") -> prefs.dlnaAllowAudio
                    mime.startsWith("image/") -> prefs.dlnaAllowImages
                    else -> false
                }
                if (!allowedByType) continue

                var matchedAny = false
                for (tIdx in targetMatchers.indices) {
                    if (targetMatchers[tIdx].second.matches(item)) {
                        if (!matchedAny) {
                            if (!fileExistsCheck(item)) break
                            matchedAny = true
                            itemIndexByUri[item.uriString] = filteredItems.size
                            filteredItems.add(item)
                        }
                        buckets[tIdx].add(item)
                    }
                }
            }

            rootContainers = targetMatchers.mapIndexed { tIdx, (target, _) ->
                DlnaContainerNode(
                    id = FolderScopeResolver.deterministicDlnaContainerId(target),
                    parentId = "0",
                    title = target.label.ifBlank { "Shared Folder" },
                    childItems = buckets[tIdx]
                )
            }
        }

        val serverName = prefs.dlnaServerName.trim().ifBlank { "AetherFiles Media Server" }
        return DlnaCatalogSnapshot(
            serverName = serverName,
            allItems = filteredItems,
            rootContainers = rootContainers,
            containersById = rootContainers.associateBy { it.id },
            itemIndexByUri = itemIndexByUri
        )
    }

    fun buildContentDirectorySoapResponse(
        soapAction: String,
        bodyText: String,
        snapshot: DlnaCatalogSnapshot,
        baseUrl: String
    ): String {
        val catalog = snapshot.allItems
        return when {
            soapAction.contains("GetSearchCapabilities", ignoreCase = true) ||
                bodyText.contains("GetSearchCapabilities", ignoreCase = true) -> {
                """<u:GetSearchCapabilitiesResponse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1"><SearchCaps>dc:title,upnp:class</SearchCaps></u:GetSearchCapabilitiesResponse>"""
            }

            soapAction.contains("GetSortCapabilities", ignoreCase = true) ||
                bodyText.contains("GetSortCapabilities", ignoreCase = true) -> {
                """<u:GetSortCapabilitiesResponse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1"><SortCaps>dc:title</SortCaps></u:GetSortCapabilitiesResponse>"""
            }

            soapAction.contains("GetSystemUpdateID", ignoreCase = true) ||
                bodyText.contains("GetSystemUpdateID", ignoreCase = true) -> {
                """<u:GetSystemUpdateIDResponse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1"><Id>1</Id></u:GetSystemUpdateIDResponse>"""
            }

            soapAction.contains("Search", ignoreCase = true) ||
                bodyText.contains(":Search", ignoreCase = true) ||
                bodyText.contains("<Search", ignoreCase = true) -> {
                val startIdx = extractXmlTagValue(bodyText, "StartingIndex")?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                val reqCount = extractXmlTagValue(bodyText, "RequestedCount")?.toIntOrNull()?.takeIf { it > 0 } ?: catalog.size
                val slice = if (startIdx >= catalog.size) emptyList() else catalog.drop(startIdx).take(reqCount)
                val itemsXml = slice.map { item ->
                    val globalIdx = snapshot.itemIndexByUri[item.uriString] ?: 0
                    buildDidlItem(globalIdx, "0", item, baseUrl)
                }.joinToString("")
                val rawDidl = wrapDidlLite(itemsXml)
                """<u:SearchResponse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1"><Result>${escapeXml(rawDidl)}</Result><NumberReturned>${slice.size}</NumberReturned><TotalMatches>${catalog.size}</TotalMatches><UpdateID>1</UpdateID></u:SearchResponse>"""
            }

            else -> {
                val objectId = extractXmlTagValue(bodyText, "ObjectID")?.takeIf { it.isNotBlank() } ?: "0"
                val browseFlag = extractXmlTagValue(bodyText, "BrowseFlag") ?: "BrowseDirectChildren"
                val startIdx = extractXmlTagValue(bodyText, "StartingIndex")?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                val reqCount = extractXmlTagValue(bodyText, "RequestedCount")?.toIntOrNull()?.takeIf { it > 0 }

                if (browseFlag.equals("BrowseMetadata", ignoreCase = true)) {
                    val inner = when {
                        objectId == "0" -> {
                            buildDidlContainer(
                                id = "0",
                                parentId = "-1",
                                title = snapshot.serverName,
                                childCount = snapshot.rootContainers.size
                            )
                        }
                        snapshot.containersById.containsKey(objectId) -> {
                            val node = snapshot.containersById.getValue(objectId)
                            buildDidlContainer(
                                id = node.id,
                                parentId = node.parentId,
                                title = node.title,
                                childCount = node.childItems.size
                            )
                        }
                        else -> {
                            val itemIdx = objectId.toIntOrNull()
                            val item = itemIdx?.let { catalog.getOrNull(it) }
                            if (item != null) buildDidlItem(itemIdx, "0", item, baseUrl) else ""
                        }
                    }
                    val returned = if (inner.isEmpty()) 0 else 1
                    val rawDidl = wrapDidlLite(inner)
                    """<u:BrowseResponse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1"><Result>${escapeXml(rawDidl)}</Result><NumberReturned>$returned</NumberReturned><TotalMatches>$returned</TotalMatches><UpdateID>1</UpdateID></u:BrowseResponse>"""
                } else {
                    if (objectId == "0") {
                        val containers = snapshot.rootContainers
                        val limit = reqCount ?: containers.size.coerceAtLeast(1)
                        val slice = if (startIdx >= containers.size) emptyList() else containers.drop(startIdx).take(limit)
                        val containersXml = slice.joinToString("") { node ->
                            buildDidlContainer(
                                id = node.id,
                                parentId = node.parentId,
                                title = node.title,
                                childCount = node.childItems.size
                            )
                        }
                        val rawDidl = wrapDidlLite(containersXml)
                        """<u:BrowseResponse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1"><Result>${escapeXml(rawDidl)}</Result><NumberReturned>${slice.size}</NumberReturned><TotalMatches>${containers.size}</TotalMatches><UpdateID>1</UpdateID></u:BrowseResponse>"""
                    } else {
                        val container = snapshot.containersById[objectId]
                        val children = container?.childItems.orEmpty()
                        val limit = reqCount ?: children.size.coerceAtLeast(1)
                        val slice = if (startIdx >= children.size) emptyList() else children.drop(startIdx).take(limit)
                        val itemsXml = slice.joinToString("") { item ->
                            val globalIdx = snapshot.itemIndexByUri[item.uriString] ?: 0
                            buildDidlItem(globalIdx, objectId, item, baseUrl)
                        }
                        val rawDidl = wrapDidlLite(itemsXml)
                        """<u:BrowseResponse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1"><Result>${escapeXml(rawDidl)}</Result><NumberReturned>${slice.size}</NumberReturned><TotalMatches>${children.size}</TotalMatches><UpdateID>1</UpdateID></u:BrowseResponse>"""
                    }
                }
            }
        }
    }

    private fun wrapDidlLite(innerXml: String): String {
        return """<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/">$innerXml</DIDL-Lite>"""
    }

    private fun buildDidlContainer(id: String, parentId: String, title: String, childCount: Int): String {
        return """<container id="${escapeXml(id)}" parentID="${escapeXml(parentId)}" restricted="1" searchable="1" childCount="$childCount"><dc:title>${escapeXml(title)}</dc:title><upnp:class>object.container.storageFolder</upnp:class></container>"""
    }

    private fun buildDidlItem(idx: Int, parentId: String, item: IndexedFileEntity, baseUrl: String): String {
        val itemClass = when {
            item.mimeType.startsWith("video/") -> "object.item.videoItem"
            item.mimeType.startsWith("audio/") -> "object.item.audioItem.musicTrack"
            else -> "object.item.imageItem.photo"
        }
        val safeTitle = escapeXml(item.displayName)
        val safeMime = escapeXml(item.mimeType)
        val safeParent = escapeXml(parentId)
        val sizeAttr = if (item.sizeBytes > 0) """ size="${item.sizeBytes}"""" else ""
        val dlnaOp = "DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000"
        return """<item id="$idx" parentID="$safeParent" restricted="1"><dc:title>$safeTitle</dc:title><upnp:class>$itemClass</upnp:class><res protocolInfo="http-get:*:$safeMime:$dlnaOp"$sizeAttr>$baseUrl/media/$idx</res></item>"""
    }

    fun extractXmlTagValue(xml: String, tagName: String): String? {
        if (xml.isEmpty() || tagName.isEmpty()) return null
        val len = xml.length
        val tagLen = tagName.length
        var idx = 0
        while (idx < len) {
            val found = xml.indexOf(tagName, idx, ignoreCase = true)
            if (found < 0) return null
            val after = found + tagLen
            if (after >= len) return null
            val nextCh = xml[after]
            val validAfter = nextCh == '>' || nextCh == ' ' || nextCh == '\t' || nextCh == '\n' || nextCh == '\r'
            if (!validAfter) {
                idx = after
                continue
            }
            // Verify opening '<' (optionally followed by namespace prefix "ns:")
            val beforeIdx = found - 1
            if (beforeIdx < 0) {
                idx = after
                continue
            }
            val isOpeningTag = if (xml[beforeIdx] == '<') {
                true
            } else if (xml[beforeIdx] == ':') {
                var p = beforeIdx - 1
                while (p >= 0 && (xml[p].isLetterOrDigit() || xml[p] == '_')) p--
                p >= 0 && xml[p] == '<'
            } else {
                false
            }
            if (!isOpeningTag) {
                idx = after
                continue
            }
            val gt = if (nextCh == '>') after else xml.indexOf('>', after)
            if (gt < 0) return null
            val closeLt = xml.indexOf('<', gt + 1)
            if (closeLt < 0) return null
            return xml.substring(gt + 1, closeLt).trim()
        }
        return null
    }

    fun escapeXml(raw: String): String {
        val len = raw.length
        var firstSpecial = -1
        for (i in 0 until len) {
            val ch = raw[i]
            if (ch == '&' || ch == '<' || ch == '>' || ch == '"' || ch == '\'') {
                firstSpecial = i
                break
            }
        }
        if (firstSpecial < 0) return raw
        // Pre-size generously for DIDL-Lite XML payloads containing many '<', '>', and '"' tokens
        val sb = StringBuilder(len + (len ushr 1) + 32)
        sb.append(raw, 0, firstSpecial)
        for (i in firstSpecial until len) {
            when (val ch = raw[i]) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
