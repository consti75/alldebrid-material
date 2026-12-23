package de.alldebrid.material.util

import de.alldebrid.material.data.model.MagnetFileNode

/**
 * Normalizes raw AllDebrid magnet file trees so folder browsing works reliably even when:
 * 1. Filenames contain embedded path separators ("Season 01/Episode 01.mkv")
 * 2. A flat torrent contains many TV episodes without subdirectories (e.g. "Show.S01E01.mkv", "Show.S02E01.mkv")
 */
object MagnetTreeOrganizer {

    private val SEASON_EPISODE_REGEX = Regex(
        """(?i)(?:^|[\s._\-\[\(])(?:s(\d{1,2})\s*[.\-_ ]?\s*e\d{1,3}|(\d{1,2})x\d{1,3}|(?:season|staffel|saison|temporada|stagione)[\s._\-]*(\d{1,2}))(?:$|[\s._\-\]\)])"""
    )

    fun organize(rawNodes: List<MagnetFileNode>): List<MagnetFileNode> {
        if (rawNodes.isEmpty()) return emptyList()

        // 1. Expand any embedded '/' or '\' paths into real folder nodes
        val expanded = expandEmbeddedPaths(rawNodes)

        // 2. Unwrap single redundant root wrapper folders (e.g. single folder "South Park" -> children)
        var current = expanded
        while (current.size == 1 && current[0].isFolder) {
            current = current[0].children
        }

        // 3. Apply virtual season grouping where helpful (recursively on flat folder levels)
        return groupFlatSeasonsRecursively(current)
    }

    private fun expandEmbeddedPaths(nodes: List<MagnetFileNode>): List<MagnetFileNode> {
        val rootChildren = linkedMapOf<String, MutableNode>()
        val looseFiles = mutableListOf<MagnetFileNode>()

        fun insertPath(segments: List<String>, fileSize: Long, fileLink: String) {
            if (segments.size == 1) {
                looseFiles.add(MagnetFileNode(name = segments[0], size = fileSize, link = fileLink))
                return
            }
            var map = rootChildren
            for (i in 0 until segments.size - 1) {
                val seg = segments[i]
                val folder = map.getOrPut(seg) { MutableNode(seg) }
                map = folder.subfolders
                if (i == segments.size - 2) {
                    folder.files.add(
                        MagnetFileNode(name = segments.last(), size = fileSize, link = fileLink)
                    )
                }
            }
        }

        for (node in nodes) {
            if (node.isFolder) {
                val sub = expandEmbeddedPaths(node.children)
                val target = rootChildren.getOrPut(node.name) { MutableNode(node.name) }
                sub.forEach { child ->
                    if (child.isFolder) {
                        mergeFolder(target.subfolders, child)
                    } else {
                        target.files.add(child)
                    }
                }
            } else if (node.link != null) {
                val cleanName = node.name.replace('\\', '/').trim('/')
                val segments = cleanName.split('/').filter { it.isNotBlank() }
                if (segments.isNotEmpty()) {
                    insertPath(segments, node.size, node.link)
                }
            }
        }

        return rootChildren.values.map { it.toImmutable() } + looseFiles
    }

    private fun mergeFolder(targetMap: MutableMap<String, MutableNode>, folder: MagnetFileNode) {
        val target = targetMap.getOrPut(folder.name) { MutableNode(folder.name) }
        folder.children.forEach { child ->
            if (child.isFolder) mergeFolder(target.subfolders, child)
            else target.files.add(child)
        }
    }

    private fun groupFlatSeasonsRecursively(nodes: List<MagnetFileNode>): List<MagnetFileNode> {
        val hasRealFolders = nodes.any { it.isFolder }
        if (hasRealFolders) {
            return nodes.map { node ->
                if (node.isFolder) node.copy(children = groupFlatSeasonsRecursively(node.children))
                else node
            }
        }

        // Only group if there are enough files to benefit from virtual season folders
        if (nodes.size < 6) return nodes

        val seasonBuckets = linkedMapOf<Int, MutableList<MagnetFileNode>>()
        val unmatched = mutableListOf<MagnetFileNode>()

        for (file in nodes) {
            val season = detectSeasonNumber(file.name)
            if (season != null) {
                seasonBuckets.getOrPut(season) { mutableListOf() }.add(file)
            } else {
                unmatched.add(file)
            }
        }

        // Activate virtual season folders when at least 2 seasons exist, or >= 50% of >= 10 files match a season
        val matchedCount = seasonBuckets.values.sumOf { it.size }
        val shouldGroup = seasonBuckets.size >= 2 || (nodes.size >= 10 && matchedCount >= nodes.size / 2)
        if (!shouldGroup) return nodes

        val virtualFolders = seasonBuckets.entries
            .sortedBy { it.key }
            .map { (seasonNum, files) ->
                val folderName = if (seasonNum == 0) {
                    "Specials (Season 00)"
                } else {
                    "Season %02d".format(seasonNum)
                }
                MagnetFileNode(
                    name = folderName,
                    children = files.sortedWith { a, b ->
                        Formatters.naturalOrderComparator.compare(a.name, b.name)
                    }
                )
            }

        return virtualFolders + unmatched.sortedWith { a, b ->
            Formatters.naturalOrderComparator.compare(a.name, b.name)
        }
    }

    internal fun detectSeasonNumber(filename: String): Int? {
        val match = SEASON_EPISODE_REGEX.find(filename) ?: return null
        val group = match.groupValues[1].ifEmpty {
            match.groupValues[2].ifEmpty { match.groupValues[3] }
        }
        return group.toIntOrNull()
    }

    private class MutableNode(val name: String) {
        val subfolders = linkedMapOf<String, MutableNode>()
        val files = mutableListOf<MagnetFileNode>()
        fun toImmutable(): MagnetFileNode = MagnetFileNode(
            name = name,
            children = subfolders.values.map { it.toImmutable() } + files
        )
    }
}
