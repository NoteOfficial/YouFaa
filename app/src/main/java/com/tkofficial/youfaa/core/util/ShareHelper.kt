package com.tkofficial.youfaa.core.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.tkofficial.youfaa.core.model.Channel
import com.tkofficial.youfaa.core.model.Playlist
import com.tkofficial.youfaa.core.model.Video
import com.tkofficial.youfaa.core.network.UrlValidator

object ShareHelper {

    fun shareVideo(context: Context, video: Video): Boolean {
        val shareUrl = UrlValidator.buildVideoShareUrl(video.id) ?: return false
        return launchSharesheet(context, "${video.title}\n$shareUrl", video.title)
    }

    fun shareChannel(context: Context, channel: Channel): Boolean {
        val shareUrl = UrlValidator.buildChannelShareUrl(channel.id) ?: return false
        return launchSharesheet(context, "${channel.name}\n$shareUrl", channel.name)
    }

    fun sharePlaylist(context: Context, playlist: Playlist): Boolean {
        if (playlist.isLocal) return false
        val shareUrl = UrlValidator.buildPlaylistShareUrl(playlist.id) ?: return false
        return launchSharesheet(context, "${playlist.title}\n$shareUrl", playlist.title)
    }

    fun openExternalHttpsUrl(context: Context, rawUrl: String): Boolean {
        if (!UrlValidator.isSafeExternalHttpsUrl(rawUrl)) return false
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(rawUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    private fun launchSharesheet(context: Context, text: String, subject: String): Boolean {
        return try {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, text)
            }
            val chooser = Intent.createChooser(sendIntent, subject).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}
