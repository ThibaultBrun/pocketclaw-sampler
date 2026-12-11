package com.pocketclaw.sampler.data

import android.content.Context
import com.pocketclaw.sampler.model.Pad
import com.pocketclaw.sampler.model.Project
import java.io.File

/**
 * Built-in factory kits (CC0 1.0 samples bundled in assets/factory, derived from
 * the TR-808 set by Edward Loveall — free for any use, no attribution required).
 *
 * Each kit maps 8 pads to curated one-shots and installs them into a new project.
 */
object FactoryKits {

    data class Kit(val id: String, val displayName: String, val dir: String,
                   val padPaths: List<Pair<String, String>>, val keyboardSample: String, val keyboardRoot: Int)

    // 8 pads per kit: (pad display name, asset path relative to factory/)
    private fun std(dir: String, kick: String, snare: String, clap: String, ch: String,
                    oh: String, b808: String, perc: String, fx: String) = listOf(
        "Kick" to "$dir/$kick",
        "Snare" to "$dir/$snare",
        "Clap" to "$dir/$clap",
        "Hat" to "$dir/$ch",
        "Open Hat" to "$dir/$oh",
        "808" to "$dir/$b808",
        "Perc" to "$dir/$perc",
        "FX" to "$dir/$fx",
    )

    val kits = listOf(
        Kit("hard-trap", "Hard Trap", "01-hard-trap", std("01-hard-trap",
            "kicks/hard-kick-01.wav", "snares/hard-snare-01.wav", "claps/clap-01.wav",
            "hi-hats/hi-hat-closed-01.wav", "open-hats/open-hat-01.wav",
            "808s/808-bass-sub.wav", "percs/perc-rimshot.wav", "fx/fx-cymbal.wav"),
            "01-hard-trap/808s/808-dist-long.wav", 36),
        Kit("bounce", "Bounce", "02-bounce", std("02-bounce",
            "kicks/bounce-kick-01.wav", "snares/bounce-snare-01.wav", "claps/clap-01.wav",
            "hi-hats/hi-hat-closed-01.wav", "open-hats/open-hat-01.wav",
            "808s/808-round-long.wav", "percs/perc-high-tom.wav", "fx/fx-cymbal.wav"),
            "02-bounce/808s/808-bass-long.wav", 36),
        Kit("soulful", "Soulful Vintage", "03-soulful-vintage", std("03-soulful-vintage",
            "kicks/vintage-kick-01.wav", "snares/vintage-snare-01.wav", "claps/vintage-clap-01.wav",
            "hi-hats/hi-hat-closed-01.wav", "open-hats/open-hat-01.wav",
            "808s/808-lofi.wav", "percs/perc-maraca.wav", "fx/fx-cymbal.wav"),
            "03-soulful-vintage/808s/808-bass-lofi.wav", 36),
    )

    /**
     * Copies a kit's samples from assets into the project's sample folder and
     * returns a Project wired to them. Caller then saves + loads into the engine.
     */
    fun install(context: Context, store: ProjectStore, kit: Kit, projectName: String): Project {
        val project = Project(name = projectName)
        val samplesDir = store.samplesDir(projectName)
        kit.padPaths.forEachIndexed { i, (name, assetPath) ->
            val outName = "${kit.id}_${i}_${assetPath.substringAfterLast('/')}"
            val outFile = File(samplesDir, outName)
            runCatching {
                context.assets.open("factory/$assetPath").use { input ->
                    outFile.outputStream().use { input.copyTo(it) }
                }
                project.pads[i].apply {
                    this.name = name
                    sampleFile = outName
                }
            }
        }
        // keyboard instrument default sample (an 808 bass, pitches nicely)
        runCatching {
            val kbName = "${kit.id}_kb_${kit.keyboardSample.substringAfterLast('/')}"
            val kbFile = File(samplesDir, kbName)
            context.assets.open("factory/${kit.keyboardSample}").use { input ->
                kbFile.outputStream().use { input.copyTo(it) }
            }
            project.keyboard.sampleFile = kbName
            project.keyboard.rootNote = kit.keyboardRoot
        }
        return project
    }
}
