/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.data.webtoapp.workspace

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

data class WorkspaceFileItem(
    val relativePath: String,
    val name: String,
    val sizeBytes: Long,
    val isEditableText: Boolean,
)

enum class WebFrameworkStarter(
    val title: String,
    val badge: String,
    val summary: String,
) {
    VANILLA("Vanilla HTML/CSS/JS", "HTML5", "Zero-dependency responsive multi-file starter"),
    TAILWIND("Tailwind CSS", "TW", "Utility-first UI with Play CDN & custom theme"),
    ALPINE("Alpine.js", "ALP", "Declarative reactive state without a bundler"),
    PREACT_HTM("Preact + HTM", "SPA", "React-style components via ES modules"),
    CANVAS_GAME("Canvas 2D Game", "2D", "60fps requestAnimationFrame loop & touch input"),
}

@Singleton
class WebWorkspaceManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val textExtensions = setOf(
        "html", "htm", "css", "js", "mjs", "json", "svg", "txt", "md", "xml",
    )

    fun workspaceDir(projectId: String): File =
        File(context.filesDir, "webtoapp/bundles/$projectId").apply { mkdirs() }

    suspend fun listFiles(projectId: String): List<WorkspaceFileItem> = withContext(Dispatchers.IO) {
        val root = workspaceDir(projectId)
        if (!root.exists()) return@withContext emptyList()
        root.walkTopDown()
            .filter { it.isFile }
            .map { file ->
                val rel = file.relativeTo(root).path.replace(File.separatorChar, '/')
                val ext = file.extension.lowercase()
                WorkspaceFileItem(
                    relativePath = rel,
                    name = file.name,
                    sizeBytes = file.length(),
                    isEditableText = ext in textExtensions,
                )
            }
            .sortedWith(compareBy<WorkspaceFileItem> { it.relativePath != "index.html" }.thenBy { it.relativePath })
            .toList()
    }

    suspend fun readFileText(projectId: String, relativePath: String): String = withContext(Dispatchers.IO) {
        val target = safeResolve(projectId, relativePath)
        if (!target.exists() || !target.isFile) return@withContext ""
        target.readText(Charsets.UTF_8)
    }

    suspend fun writeFileText(projectId: String, relativePath: String, content: String) = withContext(Dispatchers.IO) {
        val target = safeResolve(projectId, relativePath)
        target.parentFile?.mkdirs()
        target.writeText(content, Charsets.UTF_8)
    }

    suspend fun createFile(projectId: String, relativePath: String, initialContent: String = "") = withContext(Dispatchers.IO) {
        val clean = relativePath.trim().trimStart('/')
        require(clean.isNotBlank() && !clean.contains("..")) { "Invalid file name" }
        val target = safeResolve(projectId, clean)
        target.parentFile?.mkdirs()
        if (!target.exists()) {
            val starter = initialContent.ifBlank {
                when (target.extension.lowercase()) {
                    "html", "htm" -> "<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n  <meta charset=\"UTF-8\">\n  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n  <title>Page</title>\n</head>\n<body>\n  <h1>Hello</h1>\n</body>\n</html>\n"
                    "css" -> "body {\n  margin: 0;\n  font-family: system-ui, sans-serif;\n}\n"
                    "js", "mjs" -> "console.log('Ready');\n"
                    else -> ""
                }
            }
            target.writeText(starter, Charsets.UTF_8)
        }
    }

    suspend fun deleteFile(projectId: String, relativePath: String) = withContext(Dispatchers.IO) {
        val target = safeResolve(projectId, relativePath)
        if (target.exists()) target.delete()
    }

    suspend fun renameFile(projectId: String, oldPath: String, newPath: String) = withContext(Dispatchers.IO) {
        val src = safeResolve(projectId, oldPath)
        val dst = safeResolve(projectId, newPath)
        require(src.exists() && src.isFile) { "Source file not found" }
        require(!dst.exists()) { "Destination file already exists" }
        dst.parentFile?.mkdirs()
        if (!src.renameTo(dst)) {
            src.copyTo(dst, overwrite = false)
            src.delete()
        }
    }

    suspend fun importIntoWorkspace(projectId: String, uri: Uri, replaceAll: Boolean): String = withContext(Dispatchers.IO) {
        val root = workspaceDir(projectId)
        val fileName = queryFileName(uri) ?: "index.html"
        if (replaceAll) {
            root.deleteRecursively()
            root.mkdirs()
        }

        val isZip = fileName.lowercase().endsWith(".zip")
        if (isZip) {
            val extractedEntries = mutableListOf<Pair<String, ByteArray>>()
            var totalBytes = 0L
            context.contentResolver.openInputStream(uri)?.use { raw ->
                ZipInputStream(raw.buffered()).use { zis ->
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        if (!entry.isDirectory) {
                            val cleanName = entry.name.replace('\\', '/').trimStart('/')
                            if (cleanName.isNotBlank() &&
                                !cleanName.contains("..") &&
                                !cleanName.startsWith("__MACOSX/") &&
                                !cleanName.endsWith("/.DS_Store")
                            ) {
                                val bytes = zis.readBytes()
                                totalBytes += bytes.size
                                require(totalBytes <= 64L * 1024L * 1024L) { "ZIP archive exceeds 64 MB limit" }
                                extractedEntries.add(cleanName to bytes)
                            }
                        }
                        zis.closeEntry()
                    }
                }
            } ?: error("Unable to read ZIP file")

            require(extractedEntries.isNotEmpty()) { "ZIP archive contains no files" }

            // Strip a single common wrapper folder (e.g. `dist/index.html` -> `index.html`)
            val topDirs = extractedEntries.mapNotNull { (path, _) ->
                val slash = path.indexOf('/')
                if (slash > 0) path.substring(0, slash) else null
            }
            val stripPrefix = if (topDirs.size == extractedEntries.size && topDirs.distinct().size == 1) {
                topDirs.first() + "/"
            } else null

            val rootCanon = root.canonicalPath + File.separator
            val htmlCandidates = mutableListOf<String>()
            extractedEntries.forEach { (rawPath, bytes) ->
                val relPath = if (stripPrefix != null) rawPath.removePrefix(stripPrefix) else rawPath
                if (relPath.isNotBlank() && !relPath.contains("..")) {
                    val outFile = File(root, relPath).canonicalFile
                    if (outFile.path.startsWith(rootCanon)) {
                        outFile.parentFile?.mkdirs()
                        outFile.writeBytes(bytes)
                        if (relPath.lowercase().endsWith(".html") || relPath.lowercase().endsWith(".htm")) {
                            htmlCandidates.add(relPath)
                        }
                    }
                }
            }
            val bestEntry = htmlCandidates.firstOrNull { it.equals("index.html", ignoreCase = true) }
                ?: htmlCandidates.minByOrNull { it.count { ch -> ch == '/' } }
                ?: "index.html"
            return@withContext bestEntry
        } else {
            val dest = safeResolve(projectId, fileName)
            dest.parentFile?.mkdirs()
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { out -> input.copyTo(out) }
            } ?: error("Unable to read file")
            return@withContext fileName
        }
    }

    suspend fun initializeFrameworkStarter(
        projectId: String,
        appName: String,
        starter: WebFrameworkStarter,
    ): String = withContext(Dispatchers.IO) {
        val root = workspaceDir(projectId)
        root.deleteRecursively()
        root.mkdirs()

        val title = appName.ifBlank { "My App" }
        when (starter) {
            WebFrameworkStarter.VANILLA -> {
                writeFileText(
                    projectId,
                    "index.html",
                    """
                    <!DOCTYPE html>
                    <html lang="en">
                    <head>
                      <meta charset="UTF-8" />
                      <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                      <title>$title</title>
                      <link rel="stylesheet" href="styles.css" />
                    </head>
                    <body>
                      <main class="shell">
                        <span class="pill">Offline Ready</span>
                        <h1>$title</h1>
                        <p>Edit <code>index.html</code>, <code>styles.css</code>, and <code>app.js</code> directly in Toolz.</p>
                        <button id="pingBtn">Test Native Toast</button>
                      </main>
                      <script src="app.js"></script>
                    </body>
                    </html>
                    """.trimIndent() + "\n",
                )
                writeFileText(
                    projectId,
                    "styles.css",
                    """
                    :root {
                      --bg: #0f172a;
                      --card: #1e293b;
                      --ink: #f8fafc;
                      --accent: #38bdf8;
                    }
                    * { box-sizing: border-box; }
                    body {
                      margin: 0;
                      min-height: 100vh;
                      display: grid;
                      place-items: center;
                      background: var(--bg);
                      color: var(--ink);
                      font-family: system-ui, -apple-system, sans-serif;
                      padding: 24px;
                    }
                    .shell {
                      max-width: 420px;
                      width: 100%;
                      background: var(--card);
                      border-radius: 24px;
                      padding: 28px;
                      border: 1px solid rgba(255,255,255,0.08);
                    }
                    .pill {
                      display: inline-block;
                      padding: 4px 10px;
                      border-radius: 999px;
                      font-size: 12px;
                      background: rgba(56,189,248,0.16);
                      color: var(--accent);
                    }
                    button {
                      margin-top: 12px;
                      width: 100%;
                      padding: 12px 18px;
                      border-radius: 14px;
                      border: none;
                      background: var(--accent);
                      color: #082f49;
                      font-weight: 700;
                      font-size: 15px;
                    }
                    """.trimIndent() + "\n",
                )
                writeFileText(
                    projectId,
                    "app.js",
                    """
                    document.getElementById('pingBtn')?.addEventListener('click', () => {
                      if (window.ToolzBridge) {
                        window.ToolzBridge.postMessage(JSON.stringify({
                          action: 'toast',
                          message: 'Hello from $title!'
                        }));
                      } else {
                        alert('Hello from $title!');
                      }
                    });
                    """.trimIndent() + "\n",
                )
            }

            WebFrameworkStarter.TAILWIND -> {
                writeFileText(
                    projectId,
                    "index.html",
                    """
                    <!DOCTYPE html>
                    <html lang="en">
                    <head>
                      <meta charset="UTF-8" />
                      <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                      <title>$title</title>
                      <script src="https://cdn.tailwindcss.com"></script>
                    </head>
                    <body class="bg-slate-950 text-slate-100 min-h-screen flex items-center justify-center p-6">
                      <div class="max-w-sm w-full rounded-3xl bg-slate-900 border border-slate-800 p-6 space-y-4 shadow-xl">
                        <h1 class="text-2xl font-bold tracking-tight">$title</h1>
                        <p class="text-sm text-slate-400">Powered by Tailwind CSS utilities. Customize classes right inside Toolz.</p>
                        <button onclick="document.getElementById('count').textContent = Number(document.getElementById('count').textContent) + 1"
                          class="w-full py-3 rounded-2xl bg-blue-600 active:scale-95 transition font-semibold">
                          Tap count: <span id="count">0</span>
                        </button>
                      </div>
                    </body>
                    </html>
                    """.trimIndent() + "\n",
                )
            }

            WebFrameworkStarter.ALPINE -> {
                writeFileText(
                    projectId,
                    "index.html",
                    """
                    <!DOCTYPE html>
                    <html lang="en">
                    <head>
                      <meta charset="UTF-8" />
                      <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                      <title>$title</title>
                      <script defer src="https://cdn.jsdelivr.net/npm/alpinejs@3.x.x/dist/cdn.min.js"></script>
                      <link rel="stylesheet" href="styles.css" />
                    </head>
                    <body>
                      <div class="card" x-data="{ items: ['First task'], draft: '' }">
                        <h1>$title</h1>
                        <form @submit.prevent="if(draft.trim()){ items.push(draft.trim()); draft=''; }">
                          <input x-model="draft" placeholder="Add an item..." />
                          <button type="submit">Add</button>
                        </form>
                        <ul>
                          <template x-for="(item, idx) in items" :key="idx">
                            <li @click="items.splice(idx, 1)" x-text="item"></li>
                          </template>
                        </ul>
                      </div>
                    </body>
                    </html>
                    """.trimIndent() + "\n",
                )
                writeFileText(
                    projectId,
                    "styles.css",
                    "body{margin:0;padding:24px;font-family:system-ui;background:#0f172a;color:#f8fafc}.card{max-width:420px;margin:auto;background:#1e293b;padding:20px;border-radius:20px}form{display:flex;gap:8px}input{flex:1;padding:10px;border-radius:12px;border:none}button{padding:10px 16px;border-radius:12px;border:none;background:#38bdf8;font-weight:700}ul{padding-left:18px;margin-top:16px}li{padding:6px 0}\n",
                )
            }

            WebFrameworkStarter.PREACT_HTM -> {
                writeFileText(
                    projectId,
                    "index.html",
                    """
                    <!DOCTYPE html>
                    <html lang="en">
                    <head>
                      <meta charset="UTF-8" />
                      <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                      <title>$title</title>
                    </head>
                    <body style="margin:0;background:#0f172a;color:#f8fafc;font-family:system-ui;padding:24px;">
                      <div id="app"></div>
                      <script type="module" src="app.js"></script>
                    </body>
                    </html>
                    """.trimIndent() + "\n",
                )
                writeFileText(
                    projectId,
                    "app.js",
                    """
                    import { h, render } from 'https://esm.sh/preact@10.24.3';
                    import { useState } from 'https://esm.sh/preact@10.24.3/hooks';
                    import htm from 'https://esm.sh/htm@3.1.1';

                    const html = htm.bind(h);

                    function App() {
                      const [count, setCount] = useState(0);
                      return html`
                        <div style="max-width:420px;margin:40px auto;background:#1e293b;padding:24px;border-radius:24px;">
                          <h1 style="margin-top:0;">$title</h1>
                          <p style="opacity:0.75;">Preact + HTM ES-module SPA</p>
                          <button
                            onClick=${'$'}{() => setCount(c => c + 1)}
                            style="width:100%;padding:12px;border:none;border-radius:14px;background:#22d3ee;font-weight:700;">
                            Clicked ${'$'}{count} times
                          </button>
                        </div>
                      `;
                    }

                    render(html`<${'$'}{App} />`, document.getElementById('app'));
                    """.trimIndent() + "\n",
                )
            }

            WebFrameworkStarter.CANVAS_GAME -> {
                writeFileText(
                    projectId,
                    "index.html",
                    """
                    <!DOCTYPE html>
                    <html lang="en">
                    <head>
                      <meta charset="UTF-8" />
                      <meta name="viewport" content="width=device-width, initial-scale=1.0, user-scalable=no" />
                      <title>$title</title>
                      <style>
                        html, body, canvas { margin:0; padding:0; width:100%; height:100%; overflow:hidden; background:#090d16; touch-action:none; }
                      </style>
                    </head>
                    <body>
                      <canvas id="game"></canvas>
                      <script src="game.js"></script>
                    </body>
                    </html>
                    """.trimIndent() + "\n",
                )
                writeFileText(
                    projectId,
                    "game.js",
                    """
                    const canvas = document.getElementById('game');
                    const ctx = canvas.getContext('2d');
                    let w = canvas.width = innerWidth;
                    let h = canvas.height = innerHeight;
                    addEventListener('resize', () => { w = canvas.width = innerWidth; h = canvas.height = innerHeight; });

                    let orb = { x: w / 2, y: h / 2, r: 26, vx: 3, vy: 2.5 };
                    let score = 0;

                    canvas.addEventListener('pointerdown', (e) => {
                      const dx = e.clientX - orb.x;
                      const dy = e.clientY - orb.y;
                      if (Math.hypot(dx, dy) <= orb.r + 18) {
                        score++;
                        orb.vx = (Math.random() - 0.5) * 10;
                        orb.vy = (Math.random() - 0.5) * 10;
                      }
                    });

                    function loop() {
                      ctx.fillStyle = 'rgba(9,13,22,0.28)';
                      ctx.fillRect(0, 0, w, h);
                      orb.x += orb.vx; orb.y += orb.vy;
                      if (orb.x < orb.r || orb.x > w - orb.r) orb.vx *= -1;
                      if (orb.y < orb.r || orb.y > h - orb.r) orb.vy *= -1;
                      ctx.beginPath();
                      ctx.arc(orb.x, orb.y, orb.r, 0, Math.PI * 2);
                      ctx.fillStyle = '#38bdf8';
                      ctx.fill();
                      ctx.fillStyle = '#f8fafc';
                      ctx.font = 'bold 20px system-ui';
                      ctx.fillText('Score: ' + score, 20, 40);
                      requestAnimationFrame(loop);
                    }
                    loop();
                    """.trimIndent() + "\n",
                )
            }
        }
        "index.html"
    }

    private fun safeResolve(projectId: String, relativePath: String): File {
        val root = workspaceDir(projectId).canonicalFile
        val clean = relativePath.replace('\\', '/').trim().trimStart('/')
        require(clean.isNotBlank() && !clean.contains("..") && !clean.contains('\u0000')) {
            "Invalid workspace path: $relativePath"
        }
        val target = File(root, clean).canonicalFile
        require(target.path == root.path || target.path.startsWith(root.path + File.separator)) {
            "Invalid workspace path: $relativePath"
        }
        return target
    }

    private fun queryFileName(uri: Uri): String? {
        return context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
        }
    }
}
