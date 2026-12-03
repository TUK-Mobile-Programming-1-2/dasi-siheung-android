package com.dasisiheung.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards against uninjected wall-clock calls in business logic and unparameterized displayStatus() calls.
 */
class DirectClockUsageTest {
    private val targetFileTokens = listOf(
        "ViewModel",
        "Repository",
        "Requests.kt",
        "MySpace.kt",
        "Mappers.kt",
        "SearchConditions.kt",
    )

    private val directNowPattern = Regex("""\b(?:LocalDate|LocalDateTime|Instant|ZonedDateTime)\.now\(""")
    private val allowedDeclarationPattern = Regex(
        """(?:=\s*\{?\s*(?:java\.time\.)?(?:LocalDate|LocalDateTime|Instant|ZonedDateTime)\.now\(|:\s*this\(.*LocalDate\.now\()"""
    )
    private val emptyDisplayStatusPattern = Regex("""\.displayStatus\(\s*\)""")

    private fun repoRoot(): File {
        val start = System.getProperty("user.dir") ?: "."
        var dir: File? = File(start).absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile) return dir
            dir = dir.parentFile
        }
        error("Could not find settings.gradle.kts above $start")
    }

    private fun stripComments(lines: List<String>): List<String> {
        var inBlockComment = false
        return lines.map { raw ->
            val out = StringBuilder()
            var i = 0
            while (i < raw.length) {
                if (inBlockComment) {
                    val end = raw.indexOf("*/", i)
                    if (end < 0) {
                        i = raw.length
                    } else {
                        inBlockComment = false
                        i = end + 2
                    }
                } else {
                    val lineComment = raw.indexOf("//", i)
                    val blockStart = raw.indexOf("/*", i)
                    when {
                        lineComment >= 0 && (blockStart < 0 || lineComment < blockStart) -> {
                            out.append(raw, i, lineComment)
                            i = raw.length
                        }
                        blockStart >= 0 -> {
                            out.append(raw, i, blockStart)
                            inBlockComment = true
                            i = blockStart + 2
                        }
                        else -> {
                            out.append(raw, i, raw.length)
                            i = raw.length
                        }
                    }
                }
            }
            out.toString()
        }
    }

    @Test
    fun businessLogicDoesNotCallWallClockDirectly() {
        val root = repoRoot()
        val modules = root.listFiles()?.filter { it.isDirectory && File(it, "src/main").isDirectory }.orEmpty()
        assertTrue("Expected Gradle modules under $root", modules.isNotEmpty())

        val violations = mutableListOf<String>()
        for (module in modules) {
            val mainDir = File(module, "src/main")
            mainDir.walkTopDown()
                .filter { file ->
                    file.isFile &&
                        file.extension == "kt" &&
                        !file.name.contains("Fake") &&
                        targetFileTokens.any { token -> file.name.contains(token) }
                }
                .forEach { file ->
                    val codeLines = stripComments(file.readLines())
                    codeLines.forEachIndexed { index, code ->
                        if (directNowPattern.containsMatchIn(code) && !allowedDeclarationPattern.containsMatchIn(code)) {
                            val rel = file.relativeTo(root).path
                            violations += "$rel:${index + 1}: ${code.trim()}"
                        }
                    }
                }
        }
        assertTrue(
            "Direct wall-clock calls found in business logic (inject Clock/today instead):\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun featureProviderMainPassesExplicitTodayToDisplayStatus() {
        val root = repoRoot()
        val providerMain = File(root, "feature-provider/src/main")
        assertTrue(providerMain.isDirectory)

        val violations = mutableListOf<String>()
        providerMain.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val codeLines = stripComments(file.readLines())
                codeLines.forEachIndexed { index, code ->
                    if (emptyDisplayStatusPattern.containsMatchIn(code)) {
                        val rel = file.relativeTo(root).path
                        violations += "$rel:${index + 1}: ${code.trim()}"
                    }
                }
            }
        assertTrue(
            "Found displayStatus() without explicit today argument:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }
}
